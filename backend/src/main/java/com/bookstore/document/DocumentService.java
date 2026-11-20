package com.bookstore.document;

import com.bookstore.book.BookRepository;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.config.DocumentProperties;
import com.bookstore.document.dto.DocumentChunkResponse;
import com.bookstore.document.dto.DocumentResponse;
import com.bookstore.document.extraction.DocumentTextExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Nghiệp vụ quản lý tài liệu (docs/07 §9.2, docs/09 §3). Upload chỉ kiểm tra nhanh
 * (loại/đuôi/magic bytes/kích thước), việc trích xuất + index chạy nền qua job.
 *
 * <p>Hai nhóm: tài liệu {@code USER_UPLOAD} (PDF gắn một cuốn sách, nhúng vector để truy
 * hồi) và tài liệu hệ thống {@code SYSTEM_DOC} (PDF/Word/TXT không gắn sách, luôn nạp
 * nguyên văn vào ngữ cảnh trợ lý — xem {@code SystemDocContextService}).
 */
@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private static final int MAX_ORIGINAL_NAME = 500;
    private static final byte[] ZIP_MAGIC = {'P', 'K', 3, 4};

    private final DocumentRepository documentRepository;
    private final DocumentChunkRepository chunkRepository;
    private final BookRepository bookRepository;
    private final DocumentStorageService storageService;
    private final DocumentVectorIndexer vectorIndexer;
    private final DocumentProperties properties;

    public DocumentService(DocumentRepository documentRepository,
                           DocumentChunkRepository chunkRepository,
                           BookRepository bookRepository,
                           DocumentStorageService storageService,
                           DocumentVectorIndexer vectorIndexer,
                           DocumentProperties properties) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.bookRepository = bookRepository;
        this.storageService = storageService;
        this.vectorIndexer = vectorIndexer;
        this.properties = properties;
    }

    /** Upload PDF gắn với một cuốn sách (nhúng vector, truy hồi theo nội dung sách). */
    public DocumentResponse upload(UUID adminId, UUID bookId, MultipartFile file) {
        validateBookPdf(bookId, file);
        return persist(adminId, bookId, DocumentKind.USER_UPLOAD, file);
    }

    /** Upload tài liệu hệ thống/chính sách (PDF/Word/TXT), không gắn sách. */
    public DocumentResponse uploadSystem(UUID adminId, MultipartFile file) {
        validateSystemFile(file);
        return persist(adminId, null, DocumentKind.SYSTEM_DOC, file);
    }

    private DocumentResponse persist(UUID adminId, UUID bookId, DocumentKind kind, MultipartFile file) {
        byte[] bytes = fileBytes(file);
        Document document = new Document();
        document.setKind(kind);
        document.setBookId(bookId);
        document.setOriginalName(truncateName(file.getOriginalFilename()));
        document.setMimeType(resolveMimeType(file));
        document.setFileSizeBytes(file.getSize());
        document.setSyncStatus(SyncStatus.PENDING);
        document.setUploadedBy(adminId);
        // Id do Hibernate sinh — storage key (= id + đuôi gốc) chỉ biết sau khi persist.
        Document saved = documentRepository.save(document);
        String key = storageService.storageKeyFor(saved.getId(), saved.getOriginalName());
        saved.setStorageKey(key);
        saved.setStoredName(key);
        documentRepository.save(saved);
        try {
            storageService.store(key, bytes);
        } catch (RuntimeException ex) {
            // Không lưu được tệp gốc thì không tạo job: đánh FAILED ngay để admin thấy và
            // upload lại, tránh tài liệu kẹt PENDING vô thời hạn.
            saved.setSyncStatus(SyncStatus.FAILED);
            saved.setErrorMessage("Lưu tệp thất bại: " + ex.getMessage());
            documentRepository.save(saved);
            log.error("Lưu tệp thất bại cho document {}: {}", saved.getId(), ex.getMessage());
            throw ex;
        }
        vectorIndexer.enqueueUpsert(saved.getId());
        log.info("Upload tài liệu: kind={} id={} book={} name={} size={}",
                kind, saved.getId(), bookId, saved.getOriginalName(), file.getSize());
        return toResponse(saved, null, true);
    }

    /** Kiểm tra PDF gắn sách: đúng đuôi/magic + sách tồn tại. */
    private void validateBookPdf(UUID bookId, MultipartFile file) {
        requireNonEmpty(file);
        String lowerName = lowerName(file);
        if (!lowerName.endsWith(".pdf")) {
            throw new BadRequestException("DOCUMENT_NOT_PDF", "Chỉ chấp nhận tệp PDF (đuôi .pdf).");
        }
        requireSize(file);
        requirePdfMagic(file);
        if (bookId == null || bookRepository.findActiveById(bookId).isEmpty()) {
            throw new NotFoundException("Sách liên quan không tồn tại.");
        }
    }

    /** Kiểm tra tài liệu hệ thống: đuôi thuộc PDF/Word/TXT/MD, magic khớp định dạng. */
    private void validateSystemFile(MultipartFile file) {
        requireNonEmpty(file);
        String lowerName = lowerName(file);
        if (!DocumentTextExtractor.isSupported(lowerName)) {
            throw new BadRequestException("DOCUMENT_UNSUPPORTED_TYPE",
                    "Định dạng không hỗ trợ. Chỉ nhận PDF (.pdf), Word (.docx) hoặc văn bản (.txt, .md).");
        }
        requireSize(file);
        if (lowerName.endsWith(".pdf")) {
            requirePdfMagic(file);
        } else if (lowerName.endsWith(".docx")) {
            requireDocxMagic(file);
        }
    }

    private void requireNonEmpty(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("DOCUMENT_EMPTY_FILE", "Chưa chọn tệp để upload.");
        }
    }

    private void requireSize(MultipartFile file) {
        if (file.getSize() <= 0) {
            throw new BadRequestException("DOCUMENT_EMPTY_FILE", "Tệp rỗng.");
        }
        if (file.getSize() > properties.maxFileSizeBytes()) {
            throw new BadRequestException("DOCUMENT_TOO_LARGE",
                    "Tệp vượt quá giới hạn " + (properties.maxFileSizeBytes() / (1024 * 1024)) + "MB.");
        }
    }

    private void requirePdfMagic(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType != null && !contentType.toLowerCase().contains("pdf")
                && !contentType.toLowerCase().contains("octet-stream")) {
            throw new BadRequestException("DOCUMENT_NOT_PDF", "Loại nội dung tệp không phải PDF.");
        }
        byte[] magic = fileBytes(file);
        if (magic.length < 5 || magic[0] != '%' || magic[1] != 'P' || magic[2] != 'D'
                || magic[3] != 'F' || magic[4] != '-') {
            throw new BadRequestException("DOCUMENT_NOT_PDF", "Tệp không phải PDF hợp lệ (thiếu mã định danh %PDF-).");
        }
    }

    private void requireDocxMagic(MultipartFile file) {
        byte[] magic = fileBytes(file);
        if (magic.length < 4 || magic[0] != ZIP_MAGIC[0] || magic[1] != ZIP_MAGIC[1]
                || magic[2] != ZIP_MAGIC[2] || magic[3] != ZIP_MAGIC[3]) {
            throw new BadRequestException("DOCUMENT_NOT_DOCX", "Tệp không phải Word .docx hợp lệ.");
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<DocumentResponse> list(int page, int size) {
        return listByKind(DocumentKind.USER_UPLOAD, page, size);
    }

    @Transactional(readOnly = true)
    public PageResponse<DocumentResponse> listSystem(int page, int size) {
        return listByKind(DocumentKind.SYSTEM_DOC, page, size);
    }

    private PageResponse<DocumentResponse> listByKind(DocumentKind kind, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page - 1, 0), Math.min(Math.max(size, 1), 100));
        Page<Document> result = documentRepository.findByKindAndDeletedFalseOrderByCreatedAtDesc(kind, pageable);
        Map<UUID, String> titles = bookTitles(result.getContent());
        Map<UUID, String> keysById = new HashMap<>();
        for (Document document : result.getContent()) {
            keysById.put(document.getId(), document.getStorageKey());
        }
        Set<UUID> withSource = storageService.existingIds(keysById);
        return PageResponse.from(result,
                document -> toResponse(document, titles.get(document.getBookId()),
                        withSource.contains(document.getId())));
    }

    @Transactional(readOnly = true)
    public DocumentResponse detail(UUID id) {
        Document document = requireActive(id);
        String title = document.getBookId() == null ? null
                : bookRepository.findActiveById(document.getBookId())
                        .map(book -> book.getTitle()).orElse(null);
        return toResponse(document, title, storageService.exists(storageKeyOf(document)));
    }

    @Transactional(readOnly = true)
    public List<DocumentChunkResponse> chunks(UUID id) {
        Document document = requireActive(id);
        return chunkRepository.findByDocumentIdOrderByChunkIndexAsc(document.getId()).stream()
                .map(chunk -> new DocumentChunkResponse(chunk.getId(), chunk.getChunkIndex(),
                        chunk.getPageNumber(), chunk.getCharCount() == null ? 0 : chunk.getCharCount(),
                        chunk.getContent()))
                .toList();
    }

    /** Đưa tài liệu về PENDING và xếp hàng index lại (reindex/retry/index đều dùng). */
    @Transactional
    public void reindex(UUID id) {
        Document document = requireActive(id);
        if (document.getSyncStatus() == SyncStatus.PENDING
                || document.getSyncStatus() == SyncStatus.PROCESSING) {
            throw new BadRequestException("DOCUMENT_IN_PROGRESS",
                    "Tài liệu đang được xử lý, không thể xếp hàng lại lúc này.");
        }
        document.setSyncStatus(SyncStatus.PENDING);
        document.setErrorMessage(null);
        documentRepository.save(document);
        vectorIndexer.enqueueUpsert(document.getId());
        log.info("Xếp hàng reindex tài liệu: id={}", id);
    }

    @Transactional
    public void retry(UUID id) {
        Document document = requireActive(id);
        if (document.getSyncStatus() == SyncStatus.PENDING
                || document.getSyncStatus() == SyncStatus.PROCESSING) {
            throw new BadRequestException("DOCUMENT_IN_PROGRESS",
                    "Tài liệu đang được xử lý, không thể thử lại lúc này.");
        }
        document.setSyncStatus(SyncStatus.PENDING);
        document.setErrorMessage(null);
        documentRepository.save(document);
        vectorIndexer.enqueueUpsert(document.getId());
        log.info("Retry index tài liệu: id={}", id);
    }

    /** Xoá thật tài liệu: xoá chunk + file, xếp hàng xoá vector phía nền. */
    @Transactional
    public void delete(UUID id) {
        Document document = requireActive(id);
        UUID documentId = document.getId();
        chunkRepository.deleteByDocumentId(documentId);
        documentRepository.delete(document);
        storageService.deleteQuietly(storageKeyOf(document));
        vectorIndexer.enqueueDelete(documentId);
        log.info("Xoá tài liệu: id={}", documentId);
    }

    private Document requireActive(UUID id) {
        return documentRepository.findActiveById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài liệu."));
    }

    private Map<UUID, String> bookTitles(List<Document> documents) {
        List<UUID> ids = documents.stream()
                .map(Document::getBookId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, String> titles = new HashMap<>();
        if (ids.isEmpty()) {
            return titles;
        }
        bookRepository.findAllById(ids).forEach(book -> titles.put(book.getId(), book.getTitle()));
        return titles;
    }

    private static String storageKeyOf(Document document) {
        String key = document.getStorageKey();
        return key != null && !key.isBlank() ? key : document.getId() + ".pdf";
    }

    private DocumentResponse toResponse(Document document, String bookTitle, boolean sourceAvailable) {
        return new DocumentResponse(
                document.getId(),
                document.getBookId(),
                bookTitle,
                document.getOriginalName(),
                document.getMimeType(),
                document.getFileSizeBytes(),
                document.getPageCount(),
                document.getChunkCount(),
                document.getSyncStatus(),
                document.getErrorMessage(),
                document.getEmbeddingVersion(),
                document.getLastIndexedAt(),
                document.getCreatedAt(),
                document.getUpdatedAt(),
                sourceAvailable);
    }

    private static String lowerName(MultipartFile file) {
        String name = file.getOriginalFilename();
        return name == null ? "" : name.toLowerCase();
    }

    private static String resolveMimeType(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank()) {
            return contentType;
        }
        return switch (DocumentTextExtractor.extensionOf(file.getOriginalFilename())) {
            case ".docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case ".txt" -> "text/plain";
            case ".md" -> "text/markdown";
            default -> "application/pdf";
        };
    }

    private static String truncateName(String name) {
        if (name == null || name.isBlank()) {
            return "document.pdf";
        }
        String basename = name.contains("\\") || name.contains("/")
                ? name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1) : name;
        return basename.length() <= MAX_ORIGINAL_NAME ? basename : basename.substring(basename.length() - MAX_ORIGINAL_NAME);
    }

    private static byte[] fileBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (Exception ex) {
            throw new BadRequestException("DOCUMENT_READ_ERROR", "Không đọc được nội dung tệp.");
        }
    }
}
