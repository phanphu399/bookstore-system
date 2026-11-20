package com.bookstore.vector;

import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.document.Document;
import com.bookstore.document.DocumentChunk;
import com.bookstore.document.DocumentChunkWriter;
import com.bookstore.document.DocumentKind;
import com.bookstore.document.DocumentRepository;
import com.bookstore.document.chunking.ChunkingService;
import com.bookstore.document.chunking.TextChunk;
import com.bookstore.embedding.EmbeddingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Đồng bộ "mô tả sách" lên vector RAG theo khu tài liệu ảo (docs/09-rag-design.md §2.9):
 * mỗi cuốn sách có mô tả → một {@code Document} kind={@code BOOK_DESCRIPTION} + chunk mô tả
 * trong {@code document_chunks}, vector nhúng vào collection {@code document_embeddings} dùng chung
 * với PDF. Nhờ vậy RAG trả lời được câu hỏi về nội dung sách (bookTitle, mô tả, chủ đề, đối tượng…)
 * ngay cả khi chưa upload PDF nào.
 *
 * <p>Idempotent theo {@code storage_key = 'desc:' + md5(mô tả)}: mô tả không đổi thì bỏ qua,
 * mô tả đổi thì reindex (thay chunk + nâng embedding_version). Sách ngừng active/xoá → dọn
 * vector + document mồ côi. Chạy nền qua {@link BookDescriptionIndexScheduler}; có thể tắt bằng
 * {@code vector.book-description-sync.enabled=false}. Bước gọi external (embedding/Qdrant) chạy
 * NGOÀI transaction — PostgreSQL là nguồn chuẩn, Qdrant chỉ lưu vector.
 */
@Service
public class BookDescriptionIndexer {

    private static final Logger log = LoggerFactory.getLogger(BookDescriptionIndexer.class);

    private static final String STORAGE_PREFIX = "desc:";
    private static final String STORED_NAME_PREFIX = "book-description-";
    private static final String MIME_TEXT_MARKDOWN = "text/markdown";
    private static final int PAGE_NUMBER = 1;
    private static final int MAX_DOCUMENT_NAME = 500;

    private final JdbcTemplate jdbcTemplate;
    private final BookRepository bookRepository;
    private final DocumentRepository documentRepository;
    private final DocumentChunkWriter chunkWriter;
    private final ChunkingService chunkingService;
    private final EmbeddingService embeddingService;
    private final ObjectProvider<DocumentVectorStore> vectorStoreProvider;

    @Value("${vector.book-description-sync.batch-size:50}")
    private int batchSize;

    @Value("${vector.book-description-sync.min-description-chars:20}")
    private int minDescriptionChars;

    public BookDescriptionIndexer(JdbcTemplate jdbcTemplate,
                                  BookRepository bookRepository,
                                  DocumentRepository documentRepository,
                                  DocumentChunkWriter chunkWriter,
                                  ChunkingService chunkingService,
                                  EmbeddingService embeddingService,
                                  ObjectProvider<DocumentVectorStore> vectorStoreProvider) {
        this.jdbcTemplate = jdbcTemplate;
        this.bookRepository = bookRepository;
        this.documentRepository = documentRepository;
        this.chunkWriter = chunkWriter;
        this.chunkingService = chunkingService;
        this.embeddingService = embeddingService;
        this.vectorStoreProvider = vectorStoreProvider;
    }

    /** Xử lý lô sách chờ index (batch một lần), kèm dọn mồ côi. Trả số sách đã index. */
    public int processDue() {
        if (vectorStoreProvider.getIfAvailable() == null) {
            log.debug("Bỏ qua đồng bộ mô tả sách: Qdrant đang tắt (qdrant.enabled=false).");
            return 0;
        }
        int processed = 0;
        processed += cleanupOrphans();
        List<UUID> candidates = scanCandidates();
        if (!candidates.isEmpty()) {
            log.info("Đồng bộ mô tả sách: {} sách chờ index.", candidates.size());
        }
        for (UUID bookId : candidates) {
            try {
                if (processOne(bookId)) {
                    processed++;
                }
            } catch (Exception ex) {
                log.error("Đồng bộ mô tả sách thất bại cho book={}: {}", bookId, ex.getMessage());
            }
        }
        return processed;
    }

    /** Index/tái-index mô tả của MỘT sách xác định (test + trigger admin). */
    public boolean indexBook(UUID bookId) {
        if (vectorStoreProvider.getIfAvailable() == null) {
            log.debug("Bỏ qua đồng bộ mô tả sách: Qdrant đang tắt (qdrant.enabled=false).");
            return false;
        }
        try {
            return processOne(bookId);
        } catch (Exception ex) {
            log.error("Đồng bộ mô tả sách thất bại cho book={}: {}", bookId, ex.getMessage());
            return false;
        }
    }

    /** Sách active, có mô tả đủ dài, CHƯA có tài liệu mô tả COMPLETED khớp md5 hiện tại. */
    private List<UUID> scanCandidates() {
        return jdbcTemplate.query("""
                        SELECT b.id
                        FROM books b
                        WHERE b.active = true AND b.deleted = false
                          AND b.description IS NOT NULL
                          AND char_length(btrim(b.description)) >= ?
                          AND NOT EXISTS (
                              SELECT 1 FROM documents d
                              WHERE d.kind = 'BOOK_DESCRIPTION'
                                AND d.book_id = b.id
                                AND d.deleted = false
                                AND d.sync_status = 'COMPLETED'
                                AND d.storage_key = 'desc:' || md5(b.description)
                          )
                        ORDER BY b.id
                        LIMIT ?
                        """,
                (rs, rowNum) -> rs.getObject("id", UUID.class), minDescriptionChars, batchSize);
    }

    private boolean processOne(UUID bookId) {
        Book book = bookRepository.findActiveById(bookId).orElse(null);
        if (book == null || book.getDescription() == null || book.getDescription().isBlank()) {
            return false;
        }
        String storageKey = STORAGE_PREFIX + md5Hex(book.getDescription());
        Document document = documentRepository
                .findByKindAndBookIdAndDeletedFalse(DocumentKind.BOOK_DESCRIPTION, bookId).orElse(null);
        if (document != null && document.getSyncStatus() == SyncStatus.PROCESSING) {
            return false;
        }
        if (document != null && storageKey.equals(document.getStorageKey())
                && document.getSyncStatus() == SyncStatus.COMPLETED) {
            return false;
        }

        Document owned = persistMeta(document, book, storageKey);
        List<TextChunk> textChunks = chunkingService.chunkText(book.getDescription());
        if (textChunks.isEmpty()) {
            return false;
        }
        List<DocumentChunk> chunks = assemble(owned, bookId, textChunks);
        chunkWriter.replaceChunks(owned.getId(), chunks);

        List<String> contents = new ArrayList<>(textChunks.size());
        for (TextChunk textChunk : textChunks) {
            contents.add(textChunk.content());
        }
        List<float[]> vectors = embeddingService.embedBatch(contents);

        int nextVersion = owned.getEmbeddingVersion() + 1;
        store().deleteByDocumentId(owned.getId());
        store().upsertChunks(owned, nextVersion, chunks, vectors);
        markCompleted(owned, chunks.size(), nextVersion);
        log.info("Đã index mô tả sách: book={} chunks={} embeddingVersion={}", bookId, chunks.size(), nextVersion);
        return true;
    }

    /** Tạo mới hoặc cập nhật metadata tài liệu mô tả (PENDING) — lưu ngay để có id trước khi ghi chunk. */
    Document persistMeta(Document document, Book book, String storageKey) {
        Document owned = document;
        if (owned == null) {
            owned = new Document();
            owned.setKind(DocumentKind.BOOK_DESCRIPTION);
            owned.setBookId(book.getId());
            owned.setChunkCount(0);
            owned.setEmbeddingVersion(0);
        }
        owned.setOriginalName(truncate(book.getTitle(), MAX_DOCUMENT_NAME));
        owned.setStoredName(STORED_NAME_PREFIX + book.getId());
        owned.setStorageKey(storageKey);
        owned.setMimeType(MIME_TEXT_MARKDOWN);
        owned.setPageCount(PAGE_NUMBER);
        owned.setSyncStatus(SyncStatus.PENDING);
        owned.setErrorMessage(null);
        return documentRepository.save(owned);
    }

    void markCompleted(Document document, int chunkCount, int nextVersion) {
        document.setPageCount(PAGE_NUMBER);
        document.setChunkCount(chunkCount);
        document.setSyncStatus(SyncStatus.COMPLETED);
        document.setEmbeddingVersion(nextVersion);
        document.setLastIndexedAt(Instant.now());
        document.setErrorMessage(null);
        documentRepository.save(document);
    }

    /** Dọn tài liệu mô tả của sách không còn active (hoặc đã xoá): vector + chunk + document. */
    private int cleanupOrphans() {
        List<UUID> orphanIds = jdbcTemplate.queryForList("""
                        SELECT d.id
                        FROM documents d
                        WHERE d.kind = 'BOOK_DESCRIPTION' AND d.deleted = false
                          AND NOT EXISTS (
                              SELECT 1 FROM books b WHERE b.id = d.book_id AND b.active = true AND b.deleted = false
                          )
                        """,
                UUID.class);
        for (UUID documentId : orphanIds) {
            try {
                store().deleteByDocumentId(documentId);
                chunkWriter.replaceChunks(documentId, List.of());
                documentRepository.deleteById(documentId);
                log.info("Đã dọn mô tả sách mồ côi: document={}", documentId);
            } catch (Exception ex) {
                log.warn("Dọn mô tả sách mồ côi thất bại cho document={}: {}", documentId, ex.getMessage());
            }
        }
        return orphanIds.size();
    }

    private List<DocumentChunk> assemble(Document document, UUID bookId, List<TextChunk> textChunks) {
        List<DocumentChunk> chunks = new ArrayList<>(textChunks.size());
        for (int i = 0; i < textChunks.size(); i++) {
            TextChunk textChunk = textChunks.get(i);
            DocumentChunk chunk = new DocumentChunk();
            chunk.setDocumentId(document.getId());
            chunk.setBookId(bookId);
            chunk.setPageNumber(textChunk.pageNumber());
            chunk.setChunkIndex(i);
            chunk.setCharCount(textChunk.content().length());
            chunk.setContent(textChunk.content());
            chunks.add(chunk);
        }
        return chunks;
    }

    private DocumentVectorStore store() {
        DocumentVectorStore store = vectorStoreProvider.getIfAvailable();
        if (store == null) {
            throw new VectorStoreException("Qdrant đang tắt (qdrant.enabled=false) — không thể index mô tả sách.");
        }
        return store;
    }

    private static String md5Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("MD5 không khả dụng", ex);
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}