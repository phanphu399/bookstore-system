package com.bookstore.vector;

import com.bookstore.document.Document;
import com.bookstore.document.DocumentChunk;
import com.bookstore.embedding.EmbeddingService;
import com.bookstore.support.AbstractQdrantIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Upsert/tìm/xoá vector chunk trên Qdrant (docs/09 §2.6): upsert lặp phải idempotent
 * (point id deterministic) và xoá theo documentId phải dọn sạch.
 */
class DocumentVectorStoreIT extends AbstractQdrantIntegrationTest {

    @Autowired
    private DocumentVectorStore vectorStore;
    @Autowired
    private EmbeddingService embeddingService;

    @Test
    void upsert_lap_khong_nhan_doi_va_xoa_sach_doc() {
        UUID documentId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();

        Document document = new Document();
        document.setId(documentId);
        document.setBookId(bookId);
        document.setOriginalName("redis-guide.pdf");

        DocumentChunk c0 = chunk(documentId, bookId, 1, 0, "Redis is an in-memory distributed cache.");
        DocumentChunk c1 = chunk(documentId, bookId, 2, 1, "Docker containers make deployment reproducible.");
        float[] vector = embeddingService.embedOne("Redis distributed cache");

        vectorStore.upsertChunks(document, 1, List.of(c0, c1), List.of(vector, vector));
        vectorStore.upsertChunks(document, 2, List.of(c0, c1), List.of(vector, vector));

        List<DocumentVectorStore.Hit> hits = vectorStore.searchChunks(vector, 100, 0.0, null, documentId);
        assertThat(hits).hasSize(2);

        vectorStore.deleteByDocumentId(documentId);

        List<DocumentVectorStore.Hit> afterDelete = vectorStore.searchChunks(vector, 100, 0.0, null, documentId);
        assertThat(afterDelete).isEmpty();
    }

    private static DocumentChunk chunk(UUID documentId, UUID bookId, int page, int index, String content) {
        DocumentChunk chunk = new DocumentChunk();
        chunk.setDocumentId(documentId);
        chunk.setBookId(bookId);
        chunk.setPageNumber(page);
        chunk.setChunkIndex(index);
        chunk.setCharCount(content.length());
        chunk.setContent(content);
        return chunk;
    }
}