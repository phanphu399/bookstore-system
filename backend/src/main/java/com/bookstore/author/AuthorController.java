package com.bookstore.author;

import com.bookstore.author.dto.AuthorResponse;
import com.bookstore.author.dto.AuthorUpsertRequest;
import com.bookstore.common.dto.PageResponse;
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

/** Tác giả (docs/07 §3). Đọc public; ghi yêu cầu ADMIN. */
@RestController
@RequestMapping("/api/authors")
@Tag(name = "Authors", description = "Tác giả — đọc public, ghi yêu cầu ADMIN")
public class AuthorController {

    private final AuthorService authorService;

    public AuthorController(AuthorService authorService) {
        this.authorService = authorService;
    }

    @Operation(summary = "Tìm kiếm/phân trang tác giả")
    @GetMapping
    public PageResponse<AuthorResponse> search(@RequestParam(required = false) String query,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return authorService.search(query, page, size);
    }

    @Operation(summary = "Chi tiết tác giả")
    @GetMapping("/{id}")
    public AuthorResponse get(@PathVariable UUID id) {
        return authorService.get(id);
    }

    @Operation(summary = "Tạo tác giả (admin)")
    @PostMapping
    public ResponseEntity<AuthorResponse> create(@Valid @RequestBody AuthorUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authorService.create(request));
    }

    @Operation(summary = "Cập nhật tác giả (admin)")
    @PutMapping("/{id}")
    public AuthorResponse update(@PathVariable UUID id, @Valid @RequestBody AuthorUpsertRequest request) {
        return authorService.update(id, request);
    }

    @Operation(summary = "Xoá tác giả (admin)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        authorService.delete(id);
        return ResponseEntity.noContent().build();
    }
}