package com.bookstore.embedding;

import com.bookstore.config.AiProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class FakeEmbeddingProviderTest {

    private FakeEmbeddingProvider provider(int dimension) {
        return new FakeEmbeddingProvider(new AiProperties(null,
                new AiProperties.Embedding("fake", null, dimension, 96, 60L, null, null),
                null, null));
    }

    @Test
    void deterministic_va_chuan_hoa_l2() {
        FakeEmbeddingProvider provider = provider(128);
        float[] first = provider.embed(List.of("Truyện thiếu nhi về tình bạn")).get(0);
        float[] second = provider.embed(List.of("Truyện thiếu nhi về tình bạn")).get(0);

        assertThat(first).hasSize(128).containsExactly(second);
        double norm = 0;
        for (float value : first) {
            norm += (double) value * value;
        }
        assertThat(Math.sqrt(norm)).isCloseTo(1.0, within(1e-5));
    }

    @Test
    void token_trung_nhau_cho_cosine_duong() {
        FakeEmbeddingProvider provider = provider(512);
        float[] java = provider.embed(List.of("lập trình java cơ bản")).get(0);
        float[] javaNangCao = provider.embed(List.of("lập trình java nâng cao")).get(0);
        float[] nauAn = provider.embed(List.of("nấu ăn gia đình")).get(0);

        assertThat(cosine(java, javaNangCao)).isGreaterThan(0);
        assertThat(cosine(java, javaNangCao)).isGreaterThan(cosine(java, nauAn));
    }

    @Test
    void text_rong_van_tra_vector_don_vi() {
        float[] vector = provider(64).embed(List.of("   ")).get(0);
        assertThat(vector).hasSize(64);
        assertThat(vector[0]).isEqualTo(1f);
    }

    private static double cosine(float[] a, float[] b) {
        double dot = 0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
        }
        return dot;
    }
}
