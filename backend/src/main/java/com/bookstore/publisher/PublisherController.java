package com.bookstore.publisher;

import com.bookstore.common.dto.PageResponse;
import com.bookstore.publisher.dto.PublisherResponse;
import com.bookstore.publisher.dto.PublisherUpsertRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Nhà xuất bản (docs/07 §3). Đọc public; ghi yêu cầu ADMIN. */
@RestController
@RequestMapping("/api/publishers")
@Tag(name = "Publishers", description = "Nhà xuất bản — đọc public, ghi yêu cầu ADMIN")
public class PublisherController {

    private final PublisherService publisherService;

    public PublisherController(PublisherService publisherService) {
        this.publisherService = publisherService;
    }

    @Operation(summary = "Tìm kiếm/phân trang NXB")
    @GetMapping
    public PageResponse<PublisherResponse> search(@RequestParam(required = false) String query,
                                                  @RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return publisherService.search(query, page, size);
    }

    @Operation(summary = "Chi tiết NXB")
    @GetMapping("/{id}")
    public PublisherResponse get(@PathVariable UUID id) {
        return publisherService.get(id);
    }

    @Operation(summary = "Tạo NXB (admin)")
    @PostMapping
    public ResponseEntity<PublisherResponse> create(@Valid @RequestBody PublisherUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(publisherService.create(request));
    }

    @Operation(summary = "Cập nhật NXB (admin)")
    @PutMapping("/{id}")
    public PublisherResponse update(@PathVariable UUID id, @Valid @RequestBody PublisherUpsertRequest request) {
        return publisherService.update(id, request);
    }

    @Operation(summary = "Xoá NXB (admin)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        publisherService.delete(id);
        return ResponseEntity.noContent().build();
    }
}