package com.bookstore.embedding;

import com.bookstore.config.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bọc {@link EmbeddingProvider}: chia batch, kiểm tra số chiều, chuẩn hoá lỗi
 * (docs/11-embedding-design.md §5).
 *
 * <p>Cache TTL cho truy vấn đơn ({@link #embedOne}) — bật bằng
 * {@code ai.embedding.cache-ttl-minutes} (mặc định 60 phút). Câu hỏi lặp lại (gõ lại,
 * gợi ý, so sánh cùng chủ đề) bỏ được một round-trip HTTP tới provider embedding; đây
 * là một trong những nút cổ chai độ trễ của advisor. Chỉ cache {@code embedOne} (đường
 * truy vấn) — KHÔNG cache {@code embedBatch} để batch đánh index không làm loãng cache.
 *
 * <p>Mọi lỗi provider được gói lại thành {@link EmbeddingException} để tầng trên xử lý.
 */
@Service
public class EmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);

    /** Trần số vector giữ trong cache để không phình bộ nhớ (mỗi vector ~6KB ở 1536 chiều). */
    private static final int CACHE_MAX_ENTRIES = 1024;

    private final EmbeddingProvider provider;
    private final int batchSize;
    private final long cacheTtlMs;
    private final ConcurrentHashMap<String, CacheEntry> queryCache = new ConcurrentHashMap<>();

    private record CacheEntry(float[] vector, long expiresAt) {
    }

    public EmbeddingService(EmbeddingProvider provider, AiProperties props) {
        this.provider = provider;
        this.batchSize = Math.max(1, props.embedding().batchSize());
        Long ttlMinutes = props.embedding().cacheTtlMinutes();
        this.cacheTtlMs = ttlMinutes == null || ttlMinutes <= 0 ? 0 : ttlMinutes * 60_000L;
        if (cacheTtlMs > 0) {
            log.info("EmbeddingService: cache truy vấn bật, TTL={} phút, tối đa {} mục",
                    ttlMinutes, CACHE_MAX_ENTRIES);
        }
    }

    public float[] embedOne(String text) {
        if (text == null || text.isBlank()) {
            throw new EmbeddingException("Text để nhúng không được rỗng.");
        }
        if (cacheTtlMs <= 0) {
            return embedBatch(List.of(text)).get(0);
        }
        String key = text.strip();
        CacheEntry cached = queryCache.get(key);
        long now = System.currentTimeMillis();
        if (cached != null && cached.expiresAt() > now) {
            return cached.vector();
        }
        float[] vector = embedBatch(List.of(text)).get(0);
        if (queryCache.size() > CACHE_MAX_ENTRIES) {
            queryCache.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
        }
        queryCache.put(key, new CacheEntry(vector, now + cacheTtlMs));
        return vector;
    }

    public List<float[]> embedBatch(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        for (int i = 0; i < texts.size(); i++) {
            if (texts.get(i) == null || texts.get(i).isBlank()) {
                throw new EmbeddingException("Text tại vị trí " + i + " rỗng.");
            }
        }
        List<float[]> result = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += batchSize) {
            int to = Math.min(from + batchSize, texts.size());
            List<float[]> batch = callProvider(texts.subList(from, to));
            if (batch == null || batch.size() != to - from) {
                throw new EmbeddingException("Provider trả về số vector không khớp: mong đợi "
                        + (to - from) + ", nhận " + (batch == null ? 0 : batch.size()));
            }
            for (float[] vector : batch) {
                if (vector == null || vector.length != provider.dimension()) {
                    throw new EmbeddingException("Vector dimension không khớp: mong đợi "
                            + provider.dimension() + ", nhận " + (vector == null ? 0 : vector.length));
                }
                result.add(vector);
            }
        }
        return result;
    }

    private List<float[]> callProvider(List<String> texts) {
        try {
            return provider.embed(texts);
        } catch (EmbeddingException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new EmbeddingException("Nhúng thất bại (provider=" + provider.provider() + "): "
                    + ex.getMessage(), ex);
        }
    }

    public int dimension() {
        return provider.dimension();
    }

    public String model() {
        return provider.model();
    }

    public String provider() {
        return provider.provider();
    }
}
