package com.bookstore.vector;

import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.embedding.EmbeddingService;
import com.bookstore.support.AbstractQdrantIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class QdrantVectorStoreIT extends AbstractQdrantIntegrationTest {

    @Autowired
    private QdrantVectorStore vectorStore;

    @Autowired
    private EmbeddingService embeddingService;

    @Autowired
    private BookRepository bookRepository;

    @Test
    void upsert_roi_search_roi_delete() {
        UUID bookId = bookRepository.findEligibleIds().get(0);
        Book book = bookRepository.findActiveByIds(List.of(bookId)).get(0);
        float[] vector = embeddingService.embedOne("kiểm thử vector sách " + book.getTitle());

        vectorStore.upsertBook(book, vector);

        List<QdrantVectorStore.Hit> hits = vectorStore.searchBooks(vector, 5, 0.0,
                new QdrantVectorStore.BookFilter(null, null));
        assertThat(hits).extracting(QdrantVectorStore.Hit::bookId).contains(bookId);

        vectorStore.deleteBook(bookId);

        List<QdrantVectorStore.Hit> afterDelete = vectorStore.searchBooks(vector, 5, 0.0, null);
        assertThat(afterDelete).extracting(QdrantVectorStore.Hit::bookId).doesNotContain(bookId);
    }
}
