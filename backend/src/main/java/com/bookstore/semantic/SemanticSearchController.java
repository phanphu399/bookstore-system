package com.bookstore.semantic;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tìm kiếm ngữ nghĩa sách (public) — test endpoint phase 5 (docs/07 §3,§7).
 *
 * <p>Trả Book DTO thường (không trả vector thô); PostgreSQL vẫn là nguồn dữ liệu chuẩn.
 */
@RestController
@RequestMapping("/api/books/search")
@Tag(name = "Book Semantic Search", description = "Tìm sách theo ngữ nghĩa (embedding + Qdrant)")
public class SemanticSearchController {

    private final SemanticSearchService semanticSearchService;

    public SemanticSearchController(SemanticSearchService semanticSearchService) {
        this.semanticSearchService = semanticSearchService;
    }

    @Operation(summary = "Tìm sách theo ngữ nghĩa; fallback FTS nếu vector không sẵn sàng")
    @PostMapping("/semantic")
    public SemanticSearchResponse semantic(@Valid @RequestBody SemanticSearchRequest request) {
        return semanticSearchService.search(request);
    }
}
