package com.bookstore.document;

import com.bookstore.ai.metrics.RagMetrics;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.config.DocumentProperties;
import com.bookstore.document.chunking.ChunkingService;
import com.bookstore.document.chunking.TextChunk;
import com.bookstore.document.extraction.DocumentTextExtractor;
import com.bookstore.document.extraction.ExtractedText;
import com.bookstore.embedding.EmbeddingService;
import com.bookstore.vector.DocumentVectorStore;
import com.bookstore.vector.VectorStoreException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Pipeline index tài liệu (docs/09-rag-design.md §2.6,§3.4): đọc → trích văn bản
 * → chunk → embed → upsert Qdrant. Chỉ được gọi từ worker nền ({@link
 * com.bookstore.vector.VectorSyncWorker}), không chặn request; PostgreSQL là nguồn chuẩn.
 *
 * <p>Các bước gọi external (embedding/Qdrant) chạy ngoài transaction; trạng thái
 * {@code PROCESSING → COMPLETED/FAILED} được lưu từng bước bằng giao dịch riêng để lỗi
 * giữa chừng không kéo lùi metadata đã ghi. Nếu toàn bộ sự kiện lỗi, vector + chunk
 * được dọn (best-effort) và document đánh {@code FAILED}.
 *
 * <p>Tài liệu hệ thống ({@link DocumentKind#SYSTEM_DOC}) KHÔNG nhúng vector: chỉ trích
 * văn bản + chunk vào PostgreSQL để {@code SystemDocContextService} luôn nạp nguyên văn
 * vào ngữ cảnh trợ lý. Nhờ vậy chúng không phụ thuộc Qdrant/embedding.
 *
 * <p>Ngoại lệ: tài liệu không còn file gốc (đĩa ephemeral bị xoá sau deploy) nhưng
 * PostgreSQL còn chunk thì chỉ nhúng lại vector từ chunk có sẵn, không dọn chunk khi lỗi.
 */
@Service
public class DocumentIndexingService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIndexingService.class);

    private final DocumentRepository documentRepository;
    private final DocumentChunkRepository chunkRepository;
    private final DocumentChunkWriter chunkWriter;
    private final DocumentStorageService storageService;
    private final DocumentTextExtractor textExtractor;
    private final ChunkingService chunkingService;
    private final EmbeddingService embeddingService;
    private final DocumentProperties documentProperties;
    private final RagMetrics metrics;
    private final ObjectProvider<DocumentVectorStore> vectorStoreProvider;

    public DocumentIndexingService(DocumentRepository documentRepository,
                                   DocumentChunkRepository chunkRepository,
                                   DocumentChunkWriter chunkWriter,
                                   DocumentStorageService storageService,
                                   DocumentTextExtractor textExtractor,
                                   ChunkingService chunkingService,
                                   EmbeddingService embeddingService,
                                   DocumentProperties documentProperties,
                                   RagMetrics metrics,
                                   ObjectProvider<DocumentVectorStore> vectorStoreProvider) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.chunkWriter = chunkWriter;
        this.storageService = storageService;
        this.textExtractor = textExtractor;
        this.chunkingService = chunkingService;
        this.embeddingService = embeddingService;
        this.documentProperties = documentProperties;
        this.metrics = metrics;
        this.vectorStoreProvider = vectorStoreProvider;
    }

    /**
     * (Re)index một tài liệu. Tài liệu đã xoá → chỉ dọn vector. Mọi lỗi đều được quy về
     * {@code FAILED} kèm {@code error_message} rồi ném lại để job ghi nhận/retry.
     */
    public void indexDocument(UUID documentId) {
        Document document = documentRepository.findById(documentId).orElse(null);
        if (document == null || document.isDeleted()) {
            removeVectorsQuietly(document, documentId);
            return;
        }
        boolean systemDoc = document.getKind() == DocumentKind.SYSTEM_DOC;
        long startedMs = System.currentTimeMillis();
        markProcessing(document);
        if (!storageService.exists(storageKeyOf(document))) {
            try {
                reEmbedFromChunks(document, startedMs);
            } catch (Exception ex) {
                markDocumentFailed(document, describe(ex));
                metrics.recordIngestFailed(elapsedMs(startedMs));
                throw new DocumentProcessingException("Re-embed tài liệu thất bại: " + describe(ex), ex);
            }
            return;
        }
        try {
            byte[] bytes = storageService.read(storageKeyOf(document));
            ExtractedText extracted = textExtractor.extract(bytes, document.getOriginalName(), document.getMimeType());
            List<TextChunk> textChunks = chunkingService.chunk(extracted);
            if (extractedMeaningfulChars(extracted) < documentProperties.minMeaningfulChars()
                    || textChunks.isEmpty()) {
                throw new DocumentProcessingException(
                        "Tài liệu không có văn bản trích xuất được (có thể là bản scan ảnh). "
                                + "Vui lòng upload tệp có lớp chữ.");
            }
            List<DocumentChunk> chunks = assemble(document, textChunks);

            if (systemDoc) {
                indexSystemDocument(document, extracted, chunks, startedMs);
                return;
            }

            chunkWriter.replaceChunks(document.getId(), chunks);

            List<String> contents = new ArrayList<>(chunks.size());
            for (DocumentChunk chunk : chunks) {
                contents.add(chunk.getContent());
            }
            List<float[]> vectors = embeddingService.embedBatch(contents);

            int nextVersion = document.getEmbeddingVersion() + 1;
            store().deleteByDocumentId(document.getId());
            store().upsertChunks(document, nextVersion, chunks, vectors);

            markCompleted(document, extracted.pageCount(), chunks.size(), nextVersion);
            metrics.recordIngestSuccess(elapsedMs(startedMs));
            log.debug("Indexed document {} ({} chunks, {} pages, embeddingVersion={})",
                    document.getId(), chunks.size(), extracted.pageCount(), nextVersion);
        } catch (Exception ex) {
            long elapsed = elapsedMs(startedMs);
            cleanupAfterFailure(document, systemDoc);
            markDocumentFailed(document, describe(ex));
            metrics.recordIngestFailed(elapsed);
            throw new DocumentProcessingException("Index tài liệu thất bại: " + describe(ex), ex);
        }
    }

    /**
     * Tài liệu hệ thống: chỉ ghi chunk vào PostgreSQL (nguồn chuẩn để nạp vào ngữ cảnh trợ
     * lý), không gọi embedding/Qdrant — nhờ vậy index luôn thành công khi có văn bản.
     */
    private void indexSystemDocument(Document document, ExtractedText extracted,
                                     List<DocumentChunk> chunks, long startedMs) {
        chunkWriter.replaceChunks(document.getId(), chunks);
        markCompleted(document, extracted.pageCount(), chunks.size(), document.getEmbeddingVersion());
        metrics.recordIngestSuccess(elapsedMs(startedMs));
        log.info("Indexed system document {} ({} chunks, không nhúng vector)",
                document.getId(), chunks.size());
    }

    /**
     * Tài liệu mất file gốc (đĩa ephemeral bị xoá sau deploy) nhưng PostgreSQL còn chunk:
     * nhúng lại vector từ chunk text hiện có thay vì trích xuất lại. Chunk được giữ nguyên
     * nên lỗi giữa chừng KHÔNG dọn chunk (khác nhánh có file gốc) — nếu không còn chunk nào
     * thì báo lỗi để admin upload lại tài liệu.
     */
    private void reEmbedFromChunks(Document document, long startedMs) {
        List<DocumentChunk> chunks = chunkRepository.findByDocumentIdOrderByChunkIndexAsc(document.getId());
        if (chunks.isEmpty()) {
            throw new DocumentProcessingException(
                    "Mất tập tin gốc và không còn chunk đã trích xuất — vui lòng upload lại tài liệu.");
        }
        int pageCount = document.getPageCount() == null ? 0 : document.getPageCount();
        if (document.getKind() == DocumentKind.SYSTEM_DOC) {
            markCompleted(document, pageCount, chunks.size(), document.getEmbeddingVersion());
            metrics.recordIngestSuccess(elapsedMs(startedMs));
            return;
        }
        List<String> contents = new ArrayList<>(chunks.size());
        for (DocumentChunk chunk : chunks) {
            contents.add(chunk.getContent());
        }
        List<float[]> vectors = embeddingService.embedBatch(contents);
        int nextVersion = document.getEmbeddingVersion() + 1;
        store().deleteByDocumentId(document.getId());
        store().upsertChunks(document, nextVersion, chunks, vectors);
        markCompleted(document, pageCount, chunks.size(), nextVersion);
        metrics.recordIngestSuccess(elapsedMs(startedMs));
        log.info("Re-embed từ {} chunk có sẵn (thiếu file gốc): document={} embeddingVersion={}",
                chunks.size(), document.getId(), nextVersion);
    }

    /**
     * Xoá vector + chunk mồ côi khi tài liệu bị xoá mềm (job DELETE).
     * Không bọc transaction: bước gọi Qdrant phải chạy ngoài transaction để worker
     * không giữ kết nối PostgreSQL trong lúc chờ mạng (từng làm cạn pool kết nối).
     */
    public void deleteDocument(UUID documentId) {
        Document document = documentRepository.findById(documentId).orElse(null);
        if (document == null || document.getKind() != DocumentKind.SYSTEM_DOC) {
            store().deleteByDocumentId(documentId);
        }
        chunkWriter.replaceChunks(documentId, List.of());
        if (document != null) {
            document.setSyncStatus(SyncStatus.COMPLETED);
            document.setLastIndexedAt(Instant.now());
            document.setErrorMessage(null);
            documentRepository.save(document);
        }
    }

    /** Đánh dấu tài liệu index lỗi (best-effort, không che lỗi gốc của job). */
    @Transactional
    public void markFailed(UUID documentId, String reason) {
        documentRepository.findById(documentId).ifPresent(document -> {
            document.setSyncStatus(SyncStatus.FAILED);
            document.setErrorMessage(reason);
            documentRepository.save(document);
            log.warn("Index failed for document {}: {}", documentId, reason);
        });
    }

    private void markDocumentFailed(Document document, String reason) {
        document.setSyncStatus(SyncStatus.FAILED);
        document.setErrorMessage(reason);
        documentRepository.save(document);
        log.warn("Index failed for document {}: {}", document.getId(), reason);
    }

    private void markProcessing(Document document) {
        document.setSyncStatus(SyncStatus.PROCESSING);
        document.setErrorMessage(null);
        documentRepository.save(document);
    }

    private void markCompleted(Document document, int pageCount, int chunkCount, int nextVersion) {
        document.setPageCount(pageCount);
        document.setChunkCount(chunkCount);
        document.setSyncStatus(SyncStatus.COMPLETED);
        document.setEmbeddingVersion(nextVersion);
        document.setLastIndexedAt(Instant.now());
        document.setErrorMessage(null);
        documentRepository.save(document);
    }

    private void cleanupAfterFailure(Document document, boolean systemDoc) {
        if (!systemDoc) {
            try {
                store().deleteByDocumentId(document.getId());
            } catch (Exception ignored) {
                // best-effort
            }
        }
        try {
            chunkWriter.replaceChunks(document.getId(), List.of());
        } catch (Exception ignored) {
            // best-effort
        }
    }

    /** Dọn vector (best-effort) cho tài liệu đã xoá; bỏ qua tài liệu hệ thống (không có vector). */
    private void removeVectorsQuietly(Document document, UUID documentId) {
        if (document != null && document.getKind() == DocumentKind.SYSTEM_DOC) {
            return;
        }
        try {
            store().deleteByDocumentId(documentId);
        } catch (Exception ex) {
            log.debug("Bỏ qua dọn vector tài liệu {}: {}", documentId, ex.getMessage());
        }
    }

    private static String storageKeyOf(Document document) {
        String key = document.getStorageKey();
        if (key != null && !key.isBlank()) {
            return key;
        }
        return document.getId() + ".pdf";
    }

    private List<DocumentChunk> assemble(Document document, List<TextChunk> textChunks) {
        List<DocumentChunk> chunks = new ArrayList<>(textChunks.size());
        for (int i = 0; i < textChunks.size(); i++) {
            TextChunk textChunk = textChunks.get(i);
            DocumentChunk chunk = new DocumentChunk();
            chunk.setDocumentId(document.getId());
            chunk.setBookId(document.getBookId());
            chunk.setPageNumber(textChunk.pageNumber());
            chunk.setChunkIndex(i);
            chunk.setCharCount(textChunk.content().length());
            chunk.setContent(textChunk.content());
            chunks.add(chunk);
        }
        return chunks;
    }

    private static int extractedMeaningfulChars(ExtractedText extracted) {
        int total = 0;
        for (String page : extracted.pages()) {
            if (page != null) {
                total += page.stripLeading().length();
            }
        }
        return total;
    }

    private DocumentVectorStore store() {
        DocumentVectorStore store = vectorStoreProvider.getIfAvailable();
        if (store == null) {
            throw new VectorStoreException("Qdrant đang tắt (qdrant.enabled=false) — không thể index tài liệu.");
        }
        return store;
    }

    private static String describe(Throwable ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
        return root.getClass().getSimpleName() + ": " + message;
    }

    private static long elapsedMs(long startedMs) {
        return Math.max(0, System.currentTimeMillis() - startedMs);
    }
}
