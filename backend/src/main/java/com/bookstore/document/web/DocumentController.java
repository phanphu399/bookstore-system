package com.bookstore.document.web;

import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.security.CurrentUser;
import com.bookstore.document.DocumentService;
import com.bookstore.document.dto.DocumentChunkResponse;
import com.bookstore.document.dto.DocumentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Quản lý tài liệu PDF (docs/07 §9.2, docs/09 §3) — cần quyền {@code document:manage}.
 * Upload nhận multipart {@code bookId + file}; xử lý index chạy nền qua vector job.
 */
@RestController
@RequestMapping("/api/documents")
@Tag(name = "Documents", description = "Quản lý tài liệu PDF (ADMIN)")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @Operation(summary = "Upload PDF cho một sách (bắt đầu index nền)")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse upload(@RequestParam("bookId") UUID bookId,
                                   @RequestPart("file") MultipartFile file) {
        return documentService.upload(CurrentUser.id(), bookId, file);
    }

    @Operation(summary = "Danh sách tài liệu (phân trang)")
    @GetMapping
    public PageResponse<DocumentResponse> list(@RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return documentService.list(page, size);
    }

    @Operation(summary = "Upload tài liệu hệ thống/chính sách PDF/Word/TXT (không gắn sách)")
    @PostMapping(value = "/system", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse uploadSystem(@RequestPart("file") MultipartFile file) {
        return documentService.uploadSystem(CurrentUser.id(), file);
    }

    @Operation(summary = "Danh sách tài liệu hệ thống (phân trang)")
    @GetMapping("/system")
    public PageResponse<DocumentResponse> listSystem(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return documentService.listSystem(page, size);
    }

    @Operation(summary = "Chi tiết tài liệu")
    @GetMapping("/{id}")
    public DocumentResponse detail(@PathVariable UUID id) {
        return documentService.detail(id);
    }

    @Operation(summary = "Danh sách chunk đã trích xuất của tài liệu")
    @GetMapping("/{id}/chunks")
    public List<DocumentChunkResponse> chunks(@PathVariable UUID id) {
        return documentService.chunks(id);
    }

    @Operation(summary = "Xếp hàng index lại tài liệu")
    @PostMapping("/{id}/reindex")
    public DocumentResponse reindex(@PathVariable UUID id) {
        documentService.reindex(id);
        return documentService.detail(id);
    }

    /** Alias tương thích docs/07 (giữ tên /index như tài liệu API). */
    @Operation(summary = "Alias của /reindex")
    @PostMapping("/{id}/index")
    public DocumentResponse index(@PathVariable UUID id) {
        documentService.reindex(id);
        return documentService.detail(id);
    }

    @Operation(summary = "Thử xử lý lại tài liệu (sau FAILED)")
    @PostMapping("/{id}/retry")
    public DocumentResponse retry(@PathVariable UUID id) {
        documentService.retry(id);
        return documentService.detail(id);
    }

    @Operation(summary = "Xoá tài liệu (kèm chunk + vector phía nền)")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        documentService.delete(id);
    }
}