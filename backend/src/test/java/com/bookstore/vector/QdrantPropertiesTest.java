package com.bookstore.vector;

import com.bookstore.config.QdrantProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit test giá trị mặc định của cấu hình Qdrant (docs/10-qdrant-design.md §2).
 */
class QdrantPropertiesTest {

    @Test
    void defaultsWhenNull() {
        QdrantProperties props = new QdrantProperties(
                true, null, null, null, null, null, null, null, null, null, false, false, null);

        assertThat(props.bookCollection()).isEqualTo("book_embeddings");
        assertThat(props.documentCollection()).isEqualTo("document_embeddings");
        assertThat(props.dimension()).isEqualTo(1536);
        assertThat(props.distance()).isEqualToIgnoringCase("COSINE");
        assertThat(props.embeddingModel()).isEqualTo("text-embedding-3-small");
        assertThat(props.useTls()).isFalse();
    }

    @Test
    void searchDefaultsWhenNull() {
        QdrantProperties.Search search = new QdrantProperties.Search(null, null, null);
        assertThat(search.bookTopK()).isEqualTo(10);
        assertThat(search.documentTopK()).isEqualTo(4);
        assertThat(search.scoreThreshold()).isEqualTo(0.5);
    }
}