package com.bookstore.ai.llm;

import com.bookstore.ai.admin.RuntimeAiConfig;
import com.bookstore.config.AiProperties;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.openai.api.ResponseFormat;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeType;
import org.springframework.web.client.RestClientResponseException;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Provider LLM thật dùng OpenAI (hoặc gateway tương thích OpenAI) qua Spring AI
 * (docs/08 §1.4). Model/temperature/max-tokens lấy từ config, không hard-code.
 *
 * <p>Bật bằng {@code AI_LLM_PROVIDER=openai} + {@code OPENAI_API_KEY};
 * {@code OPENAI_BASE_URL} tuỳ chọn cho gateway nội bộ.
 */
@Component
@ConditionalOnProperty(name = "ai.llm.provider", havingValue = "openai")
public class OpenAiLlmProvider implements LlmProvider {

    private static final Logger log = LoggerFactory.getLogger(OpenAiLlmProvider.class);

    /** Retry lỗi nhất thời (429/5xx/timeout/mất kết nối) để giảm fallback khi upstream bận. */
    private static final int MAX_ATTEMPTS = 3;

    /** Backoff tối thiểu giữa 2 lần gọi; xem {@link #retryBackoffMs}. */
    private static final long[] RETRY_BACKOFF_MS = {1000L, 5000L};

    /** Không bao giờ chờ lâu hơn mức này dù upstream yêu cầu lâu hơn. */
    private static final long MAX_BACKOFF_MS = 30_000L;

    /** Groq báo "Please try again in 18.21s" trong body 429 — đọc để chờ đúng cửa sổ rate-limit. */
    private static final java.util.regex.Pattern RETRY_HINT =
            java.util.regex.Pattern.compile("try again in ([0-9]+(?:\\.[0-9]+)?)s",
                    java.util.regex.Pattern.CASE_INSENSITIVE);


    private final ChatModel delegate;
    private final String model;
    private final double temperature;
    private final int maxTokens;
    private final long timeoutMs;
    private final RuntimeAiConfig runtime;
    private final ExecutorService executor = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "ai-llm-call");
        thread.setDaemon(true);
        return thread;
    });

    public OpenAiLlmProvider(AiProperties props, RuntimeAiConfig runtime) {
        AiProperties.Llm config = props.llm();
        if (config.apiKey() == null || config.apiKey().isBlank()) {
            throw new IllegalStateException(
                    "AI_LLM_PROVIDER=openai nhưng OPENAI_API_KEY chưa được cấu hình.");
        }
        OpenAiApi.Builder apiBuilder = OpenAiApi.builder().apiKey(config.apiKey());
        String effectiveBaseUrl = normalizeBaseUrl(config.baseUrl());
        if (effectiveBaseUrl != null && !effectiveBaseUrl.isBlank()) {
            apiBuilder.baseUrl(effectiveBaseUrl);
        }
        this.model = config.model();
        this.temperature = config.temperature();
        this.maxTokens = config.maxTokens();
        this.timeoutMs = config.timeoutMs();
        this.runtime = runtime;
        this.delegate = OpenAiChatModel.builder()
                .openAiApi(apiBuilder.build())
                .defaultOptions(options(false))
                .retryTemplate(noInternalRetry())
                .build();
        log.info("OpenAiLlmProvider ready: model={} baseUrl={} (model/temp/tokens/timeout đọc runtime ai_settings)", model,
                effectiveBaseUrl == null || effectiveBaseUrl.isBlank() ? "default" : effectiveBaseUrl);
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

    /**
     * Tắt retry nội bộ của Spring AI (retry sát nút, không đọc Retry-After của 429) —
     * lớp {@link #complete} tự lo backoff đúng cửa sổ rate-limit thay cho nó.
     */
    private static RetryTemplate noInternalRetry() {
        return RetryTemplate.builder().maxAttempts(1).build();
    }

    @Override
    public String provider() {
        return "openai";
    }

    @Override
    public String model() {
        return runtime.effectiveModel();
    }

    @Override
    public LlmResult complete(LlmRequest request) {
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(request.systemPrompt()));
        UserMessage.Builder userBuilder = UserMessage.builder().text(request.userPrompt());
        if (request.hasImages()) {
            userBuilder.media(toMedia(request.images()));
        }
        messages.add(userBuilder.build());
        LlmException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                Future<ChatResponse> future = executor.submit(
                        () -> delegate.call(new Prompt(messages, options(request.jsonMode()))));
                long callTimeout = runtime.effectiveTimeoutMs();
                ChatResponse response = future.get(callTimeout, TimeUnit.MILLISECONDS);
                String content = response.getResult() == null ? null : response.getResult().getOutput().getText();
                if (content == null || content.isBlank()) {
                    throw new LlmException("LLM trả nội dung rỗng.", null, true);
                }
                return new LlmResult(content);
            } catch (java.util.concurrent.TimeoutException ex) {
                last = new LlmException("LLM timeout sau " + timeoutMs + "ms.", ex, true);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new LlmException("Gọi LLM bị ngắt.", ex);
            } catch (LlmException ex) {
                last = ex;
            } catch (Exception ex) {
                last = toLlmException(ex);
            }
            if (!last.isTransientError() || attempt == MAX_ATTEMPTS) {
                throw last;
            }
            long backoff = retryBackoffMs(last, attempt);
            log.warn("LLM gọi thất bại (lần {}/{}): {} — chờ {}ms rồi gọi lại",
                    attempt, MAX_ATTEMPTS, last.getMessage(), backoff);
            sleepQuietly(backoff);
        }
        throw last;
    }

    /**
     * Streaming thật: đẩy từng mảnh text của model sang {@code onDelta} ngay khi sinh ra
     * (Spring AI {@code ChatModel.stream} → Flux). Chạy đồng bộ trên luồng gọi với timeout
     * theo {@code runtime.effectiveTimeoutMs()} để không treo. Lỗi ném {@link LlmException}
     * để tầng advisor retry bằng {@link #complete} (không phát lại token, tránh trùng chữ).
     */
    @Override
    public void stream(LlmRequest request, java.util.function.Consumer<String> onDelta) {
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(request.systemPrompt()));
        UserMessage.Builder userBuilder = UserMessage.builder().text(request.userPrompt());
        if (request.hasImages()) {
            userBuilder.media(toMedia(request.images()));
        }
        messages.add(userBuilder.build());
        try {
            StringBuilder emitted = new StringBuilder();
            Flux<ChatResponse> flux = delegate.stream(new Prompt(messages, options(request.jsonMode())));
            flux.timeout(Duration.ofMillis(runtime.effectiveTimeoutMs()))
                    .toIterable()
                    .forEach(response -> {
                        if (response == null || response.getResult() == null
                                || response.getResult().getOutput() == null) {
                            return;
                        }
                        String text = response.getResult().getOutput().getText();
                        if (text != null && !text.isEmpty()) {
                            emitted.append(text);
                            if (onDelta != null) {
                                onDelta.accept(text);
                            }
                        }
                    });
            if (emitted.isEmpty()) {
                throw new LlmException("LLM stream không trả nội dung.", null, true);
            }
        } catch (LlmException ex) {
            throw ex;
        } catch (Exception ex) {
            throw toLlmException(ex);
        }
    }

    /**
     * Khoảng nghỉ trước lần gọi lại: ưu tiên thời gian upstream yêu cầu trong body 429
     * (Groq: "Please try again in 18.21s") vì backoff 500–1500ms luôn nằm trong cửa sổ
     * rate-limit → retry lại ngay vẫn 429 → rớt thẳng về fallback deterministic.
     */
    private long retryBackoffMs(LlmException ex, int attempt) {
        long base = RETRY_BACKOFF_MS[Math.min(attempt - 1, RETRY_BACKOFF_MS.length - 1)];
        String message = ex.getMessage();
        if (message != null) {
            java.util.regex.Matcher matcher = RETRY_HINT.matcher(message);
            if (matcher.find()) {
                try {
                    long requested = (long) (Double.parseDouble(matcher.group(1)) * 1000);
                    return Math.min(Math.max(base, requested), MAX_BACKOFF_MS);
                } catch (NumberFormatException ignore) {
                    // giữ backoff mặc định
                }
            }
        }
        return base;
    }

    /** Phân loại lỗi ngoài (từ delegate.call): 429/5xx/timeout/mất kết nối → transient (retry được). */
    private LlmException toLlmException(Throwable throwable) {
        Throwable root = rootCause(throwable);
        boolean transientError = isRetryableCause(root)
                || root instanceof TransientAiException
                || (root instanceof RestClientResponseException re && isRetryableStatus(re.getStatusCode().value()))
                || looksLikeRateLimit(throwable);
        return new LlmException("Gọi LLM thất bại: " + rootMessage(throwable), throwable, transientError);
    }

    /**
     * Bắt 429 qua nội dung message: gateway có thể wrap lỗi rate-limit thành exception thường
     * (mất statusCode ở tầng trên) nhưng body 429 (Groq "rate_limit_exceeded", "try again in …")
     * vẫn còn trong message — khi đó cũng phải coi là transient để backoff và thử lại.
     */
    private static boolean looksLikeRateLimit(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            String message = current.getMessage();
            if (message != null) {
                String lower = message.toLowerCase(java.util.Locale.ROOT);
                if (lower.contains("rate_limit") || lower.contains("rate limit")
                        || lower.contains("too many requests") || RETRY_HINT.matcher(message).find()) {
                    return true;
                }
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        return false;
    }

    private static boolean isRetryableStatus(int status) {
        return status == 429 || status >= 500;
    }

    private static boolean isRetryableCause(Throwable cause) {
        Throwable current = cause;
        while (current != null) {
            if (current instanceof java.io.IOException
                    || current instanceof java.util.concurrent.TimeoutException) {
                return true;
            }
            String message = current.getMessage();
            if (message != null && (message.contains("Connection reset")
                    || message.contains("timed out") || message.contains("Read timed out"))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static Throwable rootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private OpenAiChatOptions options(boolean jsonMode) {
        String effectiveModel = runtime.effectiveModel();
        double effectiveTemperature = runtime.effectiveTemperature();
        int effectiveMaxTokens = runtime.effectiveMaxTokens();
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder()
                .model(effectiveModel)
                .temperature(effectiveTemperature)
                .maxTokens(effectiveTokens(effectiveModel, effectiveMaxTokens));
        if (jsonMode) {
            builder.responseFormat(ResponseFormat.builder()
                    .type(ResponseFormat.Type.JSON_OBJECT)
                    .build());
        }
        if (isReasoningModel(effectiveModel)) {
            // Effort thấp: reasoning tokens 243 → ~40, latency ~8s → ~1.2s. TPM 8.000 của
            // gateway free-tier là nút cổ chai — mỗi token reasoning tiết kiệm được là token
            // xếp hạng/tiêu chí không bị rate-limit.
            builder.reasoningEffort("low");
        }
        return builder.build();
    }

    /**
     * Mô hình reasoning (gpt-oss, o-series, gpt-5) hỗ trợ {@code reasoning_effort};
     * model thường gửi kèm có thể bị API từ chối nên chỉ bật khi chắc chắn.
     */
    private static boolean isReasoningModel(String model) {
        if (model == null || model.isBlank()) {
            return false;
        }
        String m = model.toLowerCase(java.util.Locale.ROOT).trim();
        return m.contains("gpt-oss") || m.startsWith("o1") || m.startsWith("o3")
                || m.startsWith("o4") || m.startsWith("gpt-5");
    }

    /** Cắt bớt max_tokens cho mô hình reasoning ở effort thấp (output thật chỉ ~300 token). */
    private static int effectiveTokens(String model, int configured) {
        if (isReasoningModel(model)) {
            return Math.min(configured, 900);
        }
        return configured;
    }

    /** Chuyển ảnh bytes → {@link Media} (data URL base64) để OpenAI nhận dạng ảnh (vision). */
    private List<Media> toMedia(List<LlmRequest.LlmImage> images) {
        List<Media> media = new ArrayList<>(images.size());
        for (LlmRequest.LlmImage image : images) {
            String dataUrl = "data:" + image.mimeType() + ";base64,"
                    + Base64.getEncoder().encodeToString(image.bytes());
            media.add(Media.builder()
                    .mimeType(MimeType.valueOf(image.mimeType()))
                    .data(dataUrl)
                    .build());
        }
        return media;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
