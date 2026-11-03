package com.bookstore.vector;

import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.embedding.EmbeddingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Nghiệp vụ index một sách lên Qdrant (docs/10-qdrant-design.md §8,§9).
 *
 * <p>Chỉ được gọi từ worker nền ({@link VectorSyncWorker}) — không nằm trên đường
 * request. PostgreSQL vẫn là nguồn chuẩn; Qdrant chỉ lưu vector + payload lọc.
 *
 * <p><b>Không giữ kết nối PostgreSQL trong lúc gọi external:</b> mọi bước đọc/ghi DB
 * chỉ mở giao dịch riêng rất ngắn (mỗi lời gọi repository một giao dịch riêng), các
 * bước gọi embedding (HTTP) và upsert Qdrant chạy hoàn toàn ngoài transaction. Trước
 * đây toàn bộ {@code indexBook/indexBooksBatch} bọc trong {@code @Transactional} nên
 * mỗi job giữ nguyên một kết nối suốt thời gian chờ mạng (vài giây tới hàng chục giây),
 * worker chạy mỗi 15 giây làm cạn pool (10 kết nối) và mọi request trang chủ phải chờ
 * 30s rồi lỗi "Connection is not available". Quan hệ author/publisher/category được
 * nạp sẵn qua {@code @EntityGraph} nên entity detached vẫn đọc được sau khi đóng session.
 */
@Service
public class BookIndexingService {

    private static final Logger log = LoggerFactory.getLogger(BookIndexingService.class);

    private final BookRepository bookRepository;
    private final EmbeddingService embeddingService;
    private final BookEmbeddingTextBuilder textBuilder;
    private final ObjectProvider<QdrantVectorStore> vectorStoreProvider;

    public BookIndexingService(BookRepository bookRepository,
                               EmbeddingService embeddingService,
                               BookEmbeddingTextBuilder textBuilder,
                               ObjectProvider<QdrantVectorStore> vectorStoreProvider) {
        this.bookRepository = bookRepository;
        this.embeddingService = embeddingService;
        this.textBuilder = textBuilder;
        this.vectorStoreProvider = vectorStoreProvider;
    }

    /**
     * (Re)index một sách: sách không còn đủ điều kiện (deleted/inactive) thì xoá vector.
     */
    public void indexBook(UUID bookId) {
        Book book = bookRepository.findWithRelationsById(bookId).orElse(null);
        if (book == null || book.isDeleted() || !book.isActive()) {
            store().deleteBook(bookId);
            if (book != null) {
                book.setSyncStatus(SyncStatus.COMPLETED);
                book.setLastIndexedAt(Instant.now());
                bookRepository.save(book);
            }
            return;
        }
        String text = textBuilder.build(book);
        float[] vector = embeddingService.embedOne(text);
        store().upsertBook(book, vector);
        book.setSyncStatus(SyncStatus.COMPLETED);
        book.setEmbeddingVersion(book.getEmbeddingVersion() + 1);
        book.setLastIndexedAt(Instant.now());
        bookRepository.save(book);
        log.debug("Indexed book {} (embeddingVersion={})", book.getId(), book.getEmbeddingVersion());
    }

    /**
     * Batch (re)index danh sách sách theo ID với batch embedding và batch upsert Qdrant.
     * Nạp sách kèm quan hệ author, publisher, category để tránh LazyInitializationException.
     */
    public int indexBooksBatchByIds(List<UUID> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return 0;
        }
        List<Book> valid = bookRepository.findActiveByIds(bookIds);
        if (valid.isEmpty()) {
            return 0;
        }
        List<String> texts = new ArrayList<>(valid.size());
        for (Book b : valid) {
            texts.add(textBuilder.build(b));
        }
        List<float[]> vectors = embeddingService.embedBatch(texts);
        store().upsertBooks(valid, vectors);
        Instant now = Instant.now();
        for (Book b : valid) {
            b.setSyncStatus(SyncStatus.COMPLETED);
            b.setEmbeddingVersion(b.getEmbeddingVersion() + 1);
            b.setLastIndexedAt(now);
        }
        bookRepository.saveAll(valid);
        log.info("Batch indexed {} books to Qdrant successfully.", valid.size());
        return valid.size();
    }

    /**
     * Batch (re)index danh sách sách với batch embedding và batch upsert Qdrant.
     * Nhanh hơn gấp nhiều lần so với index từng cuốn riêng lẻ. Danh sách sách phải đã
     * được nạp quan hệ author/publisher/category trước khi truyền vào.
     */
    public int indexBooksBatch(List<Book> books) {
        if (books == null || books.isEmpty()) {
            return 0;
        }
        List<Book> valid = books.stream()
                .filter(b -> b != null && !b.isDeleted() && b.isActive())
                .toList();
        if (valid.isEmpty()) {
            return 0;
        }
        List<String> texts = new ArrayList<>(valid.size());
        for (Book b : valid) {
            texts.add(textBuilder.build(b));
        }
        List<float[]> vectors = embeddingService.embedBatch(texts);
        store().upsertBooks(valid, vectors);
        Instant now = Instant.now();
        for (Book b : valid) {
            b.setSyncStatus(SyncStatus.COMPLETED);
            b.setEmbeddingVersion(b.getEmbeddingVersion() + 1);
            b.setLastIndexedAt(now);
        }
        bookRepository.saveAll(valid);
        log.info("Batch indexed {} books to Qdrant successfully.", valid.size());
        return valid.size();
    }

    /** Xoá vector của sách (sách đã bị xoá hoặc không còn đủ điều kiện index). */
    public void deleteBook(UUID bookId) {
        store().deleteBook(bookId);
        bookRepository.findById(bookId).ifPresent(book -> {
            book.setSyncStatus(SyncStatus.COMPLETED);
            book.setLastIndexedAt(Instant.now());
            bookRepository.save(book);
        });
    }

    /** Đánh dấu sách index lỗi (best-effort, không che lỗi gốc của job). */
    public void markFailed(UUID bookId, String reason) {
        bookRepository.findById(bookId).ifPresent(book -> {
            book.setSyncStatus(SyncStatus.FAILED);
            bookRepository.save(book);
            log.warn("Index failed for book {}: {}", bookId, reason);
        });
    }

    private QdrantVectorStore store() {
        QdrantVectorStore store = vectorStoreProvider.getIfAvailable();
        if (store == null) {
            throw new VectorStoreException("Qdrant đang tắt (qdrant.enabled=false) — không thể index.");
        }
        return store;
    }
}
