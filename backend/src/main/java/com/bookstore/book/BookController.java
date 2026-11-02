package com.bookstore.book;

import com.bookstore.book.dto.BookDetailResponse;
import com.bookstore.book.dto.BookListResponse;
import com.bookstore.book.dto.BookRecommendationResponse;
import com.bookstore.book.dto.BookSuggestResponse;
import com.bookstore.book.dto.BookUpsertRequest;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.security.CurrentUser;
import com.bookstore.common.security.VisitorId;
import com.bookstore.vector.FastVectorReindexService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Sách (docs/07 §3). Đọc public; ghi theo quyền book:write. */
@RestController
@RequestMapping("/api/books")
@Tag(name = "Books", description = "Catalog sách — browse/detail public, quản lý bởi book:write")
public class BookController {

    private final BookService bookService;
    private final FastVectorReindexService fastVectorReindexService;

    public BookController(BookService bookService, FastVectorReindexService fastVectorReindexService) {
        this.bookService = bookService;
        this.fastVectorReindexService = fastVectorReindexService;
    }

    @Operation(summary = "Browse sách: FTS, filter, sort, phân trang")
    @GetMapping
    public ResponseEntity<PageResponse<BookListResponse>> browse(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String authorId,
            @RequestParam(required = false) String publisherId,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) List<String> topics,
            @RequestParam(required = false) List<String> tags,
            @RequestParam(required = false) String minPrice,
            @RequestParam(required = false) String maxPrice,
            @RequestParam(required = false) String minRating,
            @RequestParam(required = false) String available,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size,
            HttpServletRequest request,
            HttpServletResponse response) {
        // Tham số nhận dạng đều parse bền vững: URL dán tay sai (page=abc, minPrice=xyz,
        // categoryId không phải uuid, sort lạ…) được bỏ/đưa về giá trị mặc định thay vì
        // ném 400 làm trắng trang.
        PageResponse<BookListResponse> result = bookService.browse(new BookService.BrowseQuery(
                normalizeKeyword(q), parseUuid(categoryId), parseUuid(authorId), parseUuid(publisherId),
                parseLevel(level), topics, tags,
                parseDecimal(minPrice), parseDecimal(maxPrice), parseRating(minRating),
                parseBoolean(available), parseSort(sort), parsePage(page), parseSize(size, 20)));
        // Trả cookie định danh khách ẩn danh ngay ở lượt tìm đầu tiên: sau này khách có
        // đăng nhập vẫn dùng được, còn báo cáo "số người tìm" gom được nhiều lượt của
        // cùng một người thay vì tính mỗi lượt là một người.
        VisitorId.ensureCookie(request, response);
        return ResponseEntity.ok(result);
    }

    private static final java.util.Set<String> SORT_WHITELIST = java.util.Set.of(
            "newest", "sold_desc", "price_asc", "price_desc", "rating_desc", "relevance");

    private static String normalizeKeyword(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.length() > 200 ? trimmed.substring(0, 200) : trimmed;
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static BigDecimal parseDecimal(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static BigDecimal parseRating(String raw) {
        BigDecimal value = parseDecimal(raw);
        if (value == null || value.signum() < 1 || value.compareTo(BigDecimal.valueOf(5)) > 0) {
            return null;
        }
        return value;
    }

    /** Chỉ giữ trình độ hợp lệ; ALL_LEVELS và giá trị lạ → không lọc (mặc định = mọi trình độ). */
    private static String parseLevel(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim().toUpperCase();
        if (value.equals(BookLevel.ALL_LEVELS.name())) {
            return null;
        }
        try {
            BookLevel.valueOf(value);
            return value;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String parseSort(String raw) {
        if (raw == null || raw.isBlank()) {
            return "newest";
        }
        String value = raw.trim();
        return SORT_WHITELIST.contains(value) ? value : "newest";
    }

    private static boolean parseBoolean(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String value = raw.trim().toLowerCase();
        return value.equals("true") || value.equals("1") || value.equals("yes");
    }

    private static int parsePage(String raw) {
        if (raw == null || raw.isBlank()) {
            return 1;
        }
        try {
            return Math.max(Integer.parseInt(raw.trim()), 1);
        } catch (NumberFormatException ex) {
            return 1;
        }
    }

    private static int parseSize(String raw, int defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    @Operation(summary = "Gợi ý tìm kiếm theo từ khoá (search-as-you-type, public)")
    @GetMapping("/suggest")
    public BookSuggestResponse suggest(
            @RequestParam(required = false) String term,
            @RequestParam(defaultValue = "8") int limit) {
        return bookService.suggest(term, limit);
    }

    @Operation(summary = "Đề xuất sách cá nhân hóa AI theo hồ sơ người dùng (hoặc top đánh giá cho khách)")
    @GetMapping("/recommendations")
    public List<BookRecommendationResponse> recommendations(@RequestParam(defaultValue = "8") int limit) {
        return bookService.getPersonalizedRecommendations(CurrentUser.idOrNull(), limit);
    }

    @Operation(summary = "Chi tiết sách (id hoặc slug)")
    @GetMapping("/{idOrSlug}")
    public BookDetailResponse detail(@PathVariable String idOrSlug) {
        return bookService.detail(idOrSlug);
    }

    @Operation(summary = "Sách liên quan (cùng category/topics, không AI)")
    @GetMapping("/{id}/related")
    public List<BookListResponse> related(@PathVariable UUID id) {
        return bookService.related(id);
    }

    @Operation(summary = "Tạo sách (admin)")
    @PostMapping
    public ResponseEntity<BookDetailResponse> create(@Valid @RequestBody BookUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookService.create(request));
    }

    @Operation(summary = "Cập nhật sách (admin)")
    @PutMapping("/{id}")
    public BookDetailResponse update(@PathVariable UUID id, @Valid @RequestBody BookUpsertRequest request) {
        return bookService.update(id, request);
    }

    @Operation(summary = "Xoá sách (admin)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        bookService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Ép re-index vector thủ công (admin)")
    @PatchMapping("/{id}/reindex")
    public ResponseEntity<Void> reindex(@PathVariable UUID id) {
        bookService.reindex(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Re-index vector theo lô (admin) — chỉ sách chưa index, force=true để chạy lại toàn bộ")
    @PostMapping("/reindex-fast")
    public ResponseEntity<Map<String, Object>> reindexFast(@org.springframework.web.bind.annotation.RequestParam(name = "force", defaultValue = "false") boolean force) {
        return ResponseEntity.ok(fastVectorReindexService.startFastReindex(force));
    }

    @Operation(summary = "Kiểm tra tiến độ re-index toàn bộ sách (admin)")
    @GetMapping("/reindex-status")
    public ResponseEntity<Map<String, Object>> reindexStatus() {
        return ResponseEntity.ok(fastVectorReindexService.getStatus());
    }

    @Operation(summary = "Số sách mới chưa có vector để re-index (admin)")
    @GetMapping("/reindex-pending")
    public ResponseEntity<Map<String, Object>> reindexPending() {
        return ResponseEntity.ok(fastVectorReindexService.pendingStatus());
    }
}