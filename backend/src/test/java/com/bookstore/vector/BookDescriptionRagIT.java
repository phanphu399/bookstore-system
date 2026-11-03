package com.bookstore.vector;

import com.bookstore.ai.rag.RagContext;
import com.bookstore.ai.rag.RagRetrievalService;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.document.Document;
import com.bookstore.document.DocumentChunkRepository;
import com.bookstore.document.DocumentKind;
import com.bookstore.document.DocumentRepository;
import com.bookstore.support.AbstractQdrantIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm chứng RAG mô tả sách (tài liệu ảo, docs/09-rag-design.md §2.9): indexer tạo Document
 * kind=BOOK_DESCRIPTION từ mô tả sách, nhúng vào document_embeddings và trả lời truy vấn
 * qua {@link RagRetrievalService}; mô tả đổi → reindex (nâng embedding_version).
 */
class BookDescriptionRagIT extends AbstractQdrantIntegrationTest {

    @Autowired
    BookDescriptionIndexer indexer;
    @Autowired
    DocumentRepository documentRepository;
    @Autowired
    DocumentChunkRepository chunkRepository;
    @Autowired
    RagRetrievalService ragRetrievalService;

    private UUID createBook(String admin, String title, String description) {
        ResponseEntity<String> res = post("/api/books", Map.of(
                "title", title,
                "price", 150_000,
                "quantity", 10,
                "description", description,
                "topics", List.of("Python", "Lập trình"),
                "level", "BEGINNER",
                "active", true), admin);
        assertThat(res.getStatusCode().is2xxSuccessful())
                .as("create book: %s", res.getBody()).isTrue();
        return UUID.fromString(json(res).get("id").asText());
    }

    private static String longDescription(String base) {
        return base.repeat(8);
    }

    @Test
    void indexesDescriptionAsVirtualDocumentAndRetrievesIt() {
        String admin = adminToken();
        UUID bookId = createBook(admin, "Lập trình Python thực chiến",
                longDescription("Sách hướng dẫn thực hành lập trình Python từ cơ bản đến nâng cao. "));

        boolean indexed = indexer.indexBook(bookId);
        assertThat(indexed).as("indexBook phải index sách").isTrue();

        Document doc = documentRepository
                .findByKindAndBookIdAndDeletedFalse(DocumentKind.BOOK_DESCRIPTION, bookId)
                .orElseThrow();
        assertThat(doc.getSyncStatus()).isEqualTo(SyncStatus.COMPLETED);
        assertThat(doc.getChunkCount()).as("có chunk mô tả").isGreaterThan(0);
        assertThat(doc.getEmbeddingVersion()).isEqualTo(1);
        assertThat(doc.getStorageKey()).startsWith("desc:");
        assertThat(chunkRepository.findByDocumentIdOrderByChunkIndexAsc(doc.getId()))
                .allMatch(chunk -> chunk.getPageNumber() == 1);

        RagContext context = ragRetrievalService.retrieve("Nội dung sách Python thực chiến nói về gì?", null, null);
        assertThat(context.chunks()).as("truy vấn nội dung mô tả sách").isNotEmpty();
        assertThat(context.chunks())
                .anyMatch(chunk -> chunk.bookId().equals(bookId));
        assertThat(context.chunks())
                .allMatch(chunk -> chunk.bookTitle() != null && !chunk.bookTitle().isBlank());
    }

    @Test
    void reindexesWhenDescriptionChanges() {
        String admin = adminToken();
        UUID bookId = createBook(admin, "Sách quản trị kinh doanh",
                longDescription("Sách quản trị kinh doanh hiện đại dành cho người điều hành. "));

        assertThat(indexer.indexBook(bookId)).isTrue();
        Document doc = documentRepository
                .findByKindAndBookIdAndDeletedFalse(DocumentKind.BOOK_DESCRIPTION, bookId)
                .orElseThrow();
        assertThat(doc.getEmbeddingVersion()).isEqualTo(1);

        jdbc.update("update books set description = ? where id = ?",
                longDescription("Phiên bản mới bổ sung chiến lược marketing số tổng thể toàn diện. "), bookId);

        assertThat(indexer.indexBook(bookId)).isTrue();
        Document updated = documentRepository
                .findByKindAndBookIdAndDeletedFalse(DocumentKind.BOOK_DESCRIPTION, bookId)
                .orElseThrow();
        assertThat(updated.getEmbeddingVersion()).as("mô tả đổi → reindex").isEqualTo(2);
        assertThat(updated.getStorageKey()).isNotEqualTo(doc.getStorageKey());
        assertThat(updated.getChunkCount()).isEqualTo(doc.getChunkCount());
    }
}