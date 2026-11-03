package com.bookstore.embedding;

import com.bookstore.config.AiProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Provider giả lập — deterministic, không gọi mạng, dùng cho test/dev (docs/11 §4).
 *
 * <p>Sinh vector bằng bag-of-words hashing (FNV-1a) rồi chuẩn hoá L2: text giống nhau
 * cho vector giống nhau, token trùng nhau cho cosine &gt; 0. Không mang ngữ nghĩa thật.
 */
@Component
@ConditionalOnProperty(name = "ai.embedding.provider", havingValue = "fake", matchIfMissing = true)
public class FakeEmbeddingProvider implements EmbeddingProvider {

    private static final long FNV_OFFSET_BASIS = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;

    private final int dimension;

    public FakeEmbeddingProvider(AiProperties props) {
        this.dimension = props.embedding().dimension();
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        return texts.stream().map(this::vectorize).toList();
    }

    @Override
    public int dimension() {
        return dimension;
    }

    @Override
    public String model() {
        return "fake-hash-v1";
    }

    @Override
    public String provider() {
        return "fake";
    }

    private float[] vectorize(String text) {
        float[] vector = new float[dimension];
        if (text != null) {
            for (String token : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{Nd}]+")) {
                if (token.isEmpty()) {
                    continue;
                }
                long hash = fnv1a(token);
                int index = (int) Math.floorMod(hash, (long) dimension);
                float sign = ((hash >>> 33) & 1L) == 0L ? 1f : -1f;
                vector[index] += sign;
            }
        }
        double norm = 0;
        for (float value : vector) {
            norm += (double) value * value;
        }
        norm = Math.sqrt(norm);
        if (norm == 0) {
            vector[0] = 1f;
            return vector;
        }
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) (vector[i] / norm);
        }
        return vector;
    }

    private static long fnv1a(String value) {
        long hash = FNV_OFFSET_BASIS;
        for (int i = 0; i < value.length(); i++) {
            hash ^= value.charAt(i);
            hash *= FNV_PRIME;
        }
        return hash;
    }
}
