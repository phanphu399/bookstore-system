package com.bookstore.embedding;

import com.bookstore.config.AiProperties;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmbeddingServiceTest {

    private AiProperties props(int batchSize) {
        return new AiProperties(null,
                new AiProperties.Embedding("fake", null, 1536, batchSize, 60L, null, null),
                null, null);
    }

    @Test
    void chia_batch_theo_cau_hinh() {
        List<Integer> calls = new ArrayList<>();
        EmbeddingProvider provider = stub(2, texts -> {
            calls.add(texts.size());
            return texts.stream().map(text -> new float[]{1f, 0f}).toList();
        });

        List<float[]> vectors = new EmbeddingService(provider, props(2))
                .embedBatch(List.of("a", "b", "c", "d", "e"));

        assertThat(vectors).hasSize(5);
        assertThat(calls).containsExactly(2, 2, 1);
    }

    @Test
    void sai_so_chieu_thi_nem_loi() {
        EmbeddingProvider provider = stub(3, texts ->
                texts.stream().map(text -> new float[]{1f, 0f}).toList());

        assertThatThrownBy(() -> new EmbeddingService(provider, props(10)).embedBatch(List.of("a")))
                .isInstanceOf(EmbeddingException.class)
                .hasMessageContaining("dimension");
    }

    @Test
    void loi_provider_duoc_boc_thanh_embedding_exception() {
        EmbeddingProvider provider = stub(1, texts -> {
            throw new IllegalStateException("mất kết nối");
        });

        assertThatThrownBy(() -> new EmbeddingService(provider, props(10)).embedOne("abc"))
                .isInstanceOf(EmbeddingException.class)
                .hasMessageContaining("mất kết nối");
    }

    @Test
    void text_rong_bi_tu_choi() {
        assertThatThrownBy(() -> new EmbeddingService(stub(1, texts -> List.of(new float[]{1f})), props(10))
                .embedOne("  "))
                .isInstanceOf(EmbeddingException.class);
    }

    private EmbeddingProvider stub(int dimension, java.util.function.Function<List<String>, List<float[]>> embed) {
        return new EmbeddingProvider() {
            @Override
            public List<float[]> embed(List<String> texts) {
                return embed.apply(texts);
            }

            @Override
            public int dimension() {
                return dimension;
            }

            @Override
            public String model() {
                return "stub-model";
            }

            @Override
            public String provider() {
                return "stub";
            }
        };
    }
}
