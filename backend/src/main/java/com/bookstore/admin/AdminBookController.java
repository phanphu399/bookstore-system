package com.bookstore.admin;

import com.bookstore.admin.dto.AdminBookListResponse;
import com.bookstore.admin.dto.AdminBookSalesResponse;
import com.bookstore.book.BookLevel;
import com.bookstore.book.BookService;
import com.bookstore.book.dto.BookDetailResponse;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.common.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Quản lý sách cho trang admin (docs/07 §3).
 *
 * <p>Yêu cầu {@code dashboard:view} (đã bao phủ bởi {@code /api/admin/**} trong SecurityConfig).
 * Trả về số liệu kinh doanh thật lấy từ {@code order_items} nên quản trị có thể sắp xếp/lọc
 * theo doanh thu, lượt bán, tồn kho — điều mà endpoint public {@code GET /api/books} không
 * đáp ứng được (nó chỉ trả sách đang active).
 */
@RestController
@RequestMapping("/api/admin/books")
@Tag(name = "Admin", description = "Quản lý sách + báo cáo doanh số (ADMIN, dashboard:view)")
public class AdminBookController {

    private final AdminBookService adminBookService;
    private final BookService bookService;

    public AdminBookController(AdminBookService adminBookService, BookService bookService) {
        this.adminBookService = adminBookService;
        this.bookService = bookService;
    }

    @Operation(summary = "Danh sách sách quản trị kèm doanh thu/lượt bán thật")
    @GetMapping
    public PageResponse<AdminBookListResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false, defaultValue = "all") String stock,
            @RequestParam(required = false, defaultValue = "all") String status,
            @RequestParam(required = false) SyncStatus syncStatus,
            @RequestParam(required = false) BookLevel level,
            @RequestParam(required = false, defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminBookService.list(new AdminBookService.BookQuery(
                q, categoryId, stock, status, syncStatus, level, sort, page, size));
    }

    @Operation(summary = "Tổng kho: số sách hết hàng, sắp hết hết và giá trị tồn kho")
    @GetMapping("/stock-summary")
    public AdminBookService.StockSummary stockSummary() {
        return adminBookService.stockSummary();
    }

    @Operation(summary = "Báo cáo doanh số chi tiết của một cuốn sách")
    @GetMapping("/{id}/sales")
    public AdminBookSalesResponse sales(@PathVariable UUID id) {
        return adminBookService.sales(id);
    }

    /**
     * Chi tiết một cuốn cho form quản trị — endpoint public {@code GET /api/books/{id}}
     * chỉ trả sách {@code active}, nên sách đang ẩn sẽ 404 nếu dùng nó để sửa.
     */
    @Operation(summary = "Chi tiết một cuốn sách trong quản trị (kể cả sách đang ẩn)")
    @GetMapping("/{id}")
    public com.bookstore.book.dto.BookDetailResponse detail(@PathVariable UUID id) {
        return bookService.adminDetail(id);
    }
}