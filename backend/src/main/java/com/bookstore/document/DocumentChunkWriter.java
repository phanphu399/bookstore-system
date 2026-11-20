package com.bookstore.document;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Ghi chunk vào {@code document_chunks} trong MỘT giao dịch (xóa chunk cũ → chèn mới)
 * để reindex không để lại chunk mồ côi. Tách khỏi pipeline index để phần gọi external
 * (embeddiong/Qdrant) chạy NGOÀI transaction.
 */
@Component
public class DocumentChunkWriter {

    private final DocumentChunkRepository chunkRepository;

    public DocumentChunkWriter(DocumentChunkRepository chunkRepository) {
        this.chunkRepository = chunkRepository;
    }

    @Transactional
    public void replaceChunks(UUID documentId, List<DocumentChunk> chunks) {
        chunkRepository.deleteByDocumentId(documentId);
        if (!chunks.isEmpty()) {
            chunkRepository.saveAll(chunks);
        }
    }
}