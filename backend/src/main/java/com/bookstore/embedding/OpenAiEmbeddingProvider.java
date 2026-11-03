package com.bookstore.embedding;

import com.bookstore.config.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Provider thật dùng OpenAI (hoặc gateway tương thích OpenAI) qua Spring AI
 * (docs/11-embedding-design.md §4). Model/dimension lấy từ config, không hard-code.
 *
 * <p>Bật bằng {@code AI_EMBEDDING_PROVIDER=openai} + {@code OPENAI_API_KEY};
 * {@code OPENAI_BASE_URL} tuỳ chọn cho gateway nội bộ.
 * Hỗ trợ xoay vòng nhiều API key nếu một key bị chạm quota (429/RESOURCE_EXHAUSTED).
 */
@Component
@ConditionalOnProperty(name = "ai.embedding.provider", havingValue = "openai")
public class OpenAiEmbeddingProvider implements EmbeddingProvider {

    private static final Logger log = LoggerFactory.getLogger(OpenAiEmbeddingProvider.class);

    private final List<OpenAiEmbeddingModel> delegates;
    private final AtomicInteger currentKeyIndex = new AtomicInteger(0);
    private final int dimension;
    private final String model;

    public OpenAiEmbeddingProvider(AiProperties props) {
        AiProperties.Embedding config = props.embedding();
        if (config.apiKey() == null || config.apiKey().isBlank()) {
            throw new IllegalStateException(
                    "AI_EMBEDDING_PROVIDER=openai nhưng OPENAI_API_KEY chưa được cấu hình.");
        }
        String effectiveBaseUrl = normalizeBaseUrl(config.baseUrl());
        OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                .model(config.model())
                .dimensions(config.dimension())
                .build();

        Set<String> keys = new LinkedHashSet<>();
        for (String k : config.apiKey().split(",")) {
            if (k != null && !k.isBlank()) {
                keys.add(k.strip());
            }
        }
        // Thêm llm key làm backup nếu có và chưa nằm trong tập key
        if (props.llm() != null && props.llm().apiKey() != null && !props.llm().apiKey().isBlank()) {
            keys.add(props.llm().apiKey().strip());
        }

        List<OpenAiEmbeddingModel> list = new ArrayList<>();
        for (String key : keys) {
            OpenAiApi.Builder apiBuilder = OpenAiApi.builder().apiKey(key);
            if (effectiveBaseUrl != null && !effectiveBaseUrl.isBlank()) {
                apiBuilder.baseUrl(effectiveBaseUrl);
            }
            list.add(new OpenAiEmbeddingModel(apiBuilder.build(), MetadataMode.NONE, options));
        }
        this.delegates = list;
        this.dimension = config.dimension();
        this.model = config.model();
        log.info("OpenAiEmbeddingProvider ready: model={} dimension={} baseUrl={} poolSize={}",
                model, dimension, effectiveBaseUrl == null || effectiveBaseUrl.isBlank() ? "default" : effectiveBaseUrl,
                delegates.size());
    }

    static String normalizeBaseUrl(String url) {
        if (url == null || url.isBlank()) {
            return url;
        }
        String normalized = url.strip();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.endsWith("/v1")) {
            normalized = normalized.substring(0, normalized.length() - 3);
        }
        return normalized;
    }

    private static final int MAX_CHUNK_SIZE = 10;

    @Override
    public List<float[]> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        if (texts.size() <= MAX_CHUNK_SIZE) {
            return embedChunk(texts);
        }
        List<float[]> results = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i += MAX_CHUNK_SIZE) {
            int end = Math.min(i + MAX_CHUNK_SIZE, texts.size());
            results.addAll(embedChunk(texts.subList(i, end)));
        }
        return results;
    }

    private List<float[]> embedChunk(List<String> texts) {
        int attempts = delegates.size();
        Exception lastEx = null;
        for (int i = 0; i < attempts; i++) {
            int idx = (currentKeyIndex.get() + i) % delegates.size();
            try {
                return delegates.get(idx).embed(texts);
            } catch (Exception ex) {
                lastEx = ex;
                String msg = ex.getMessage() != null ? ex.getMessage() : "";
                boolean isRateLimit = msg.contains("429") || msg.contains("RESOURCE_EXHAUSTED") || msg.contains("quota");
                if (isRateLimit && delegates.size() > 1) {
                    int nextIdx = (idx + 1) % delegates.size();
                    log.warn("Gemini embedding key #{} chạm ngưỡng quota/rate-limit. Tự động chuyển sang key #{} trong pool...",
                            idx + 1, nextIdx + 1);
                    currentKeyIndex.set(nextIdx);
                    continue;
                }
                throw new EmbeddingException("Gọi OpenAI embedding thất bại: " + ex.getMessage(), ex);
            }
        }
        throw new EmbeddingException("Toàn bộ API key embedding (" + delegates.size() + " key) đều vượt quota: "
                + (lastEx != null ? lastEx.getMessage() : "unknown"), lastEx);
    }


    @Override
    public int dimension() {
        return dimension;
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public String provider() {
        return "openai";
    }
}
