package com.bookstore.report;

import com.bookstore.report.dto.ReportCatalogResponse;
import com.bookstore.report.dto.ReportExportRequest;
import com.bookstore.report.dto.ReportQueryRequest;
import com.bookstore.report.dto.ReportResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * Báo cáo quản trị đa chiều (yêu cầu "thống kê tùy biến").
 *
 * <p>Một endpoint phục vụ mọi báo cáo: client chọn bộ dữ liệu, chiều, chỉ số, khoảng
 * thời gian và bộ lọc; backend dựng SQL từ whitelist. Thêm một loại báo cáo mới không
 * phải thêm endpoint.
 */
@RestController
@RequestMapping("/api/admin/reports")
@Tag(name = "Admin", description = "Báo cáo quản trị (ADMIN, dashboard:view)")
public class ReportController {

    private final ReportService reportService;
    private final ReportRegistry registry;
    private final ReportExportService exportService;

    public ReportController(ReportService reportService, ReportRegistry registry,
                            ReportExportService exportService) {
        this.reportService = reportService;
        this.registry = registry;
        this.exportService = exportService;
    }

    @Operation(summary = "Danh sách bộ dữ liệu, chiều và chỉ số có thể chọn")
    @GetMapping("/catalog")
    public ReportCatalogResponse catalog() {
        return ReportCatalogResponse.of(registry.all());
    }

    @Operation(summary = "Chạy báo cáo theo chiều/chỉ số/bộ lọc tuỳ chọn")
    @PostMapping("/query")
    public ReportResponse query(@Valid @RequestBody ReportQueryRequest request) {
        return reportService.query(request);
    }

    /**
     * Xuất báo cáo đúng cấu hình đang xem ra CSV/XLSX.
     *
     * <p>PDF và in không có ở đây: font mặc định của thư viện PDF không hiển thị được
     * tiếng Việt có dấu, nên hai việc đó làm ở trình duyệt (xem màn hình báo cáo).
     */
    @Operation(summary = "Xuất báo cáo ra CSV hoặc XLSX")
    @PostMapping("/export")
    public ResponseEntity<byte[]> export(@Valid @RequestBody ReportExportRequest request) {
        ReportExportService.ReportExportFile file = exportService.export(request);
        // Tên file có dấu: header phải là UTF-8 để trình duyệt tự lấy đúng tên.
        String disposition = ContentDisposition.attachment()
                .filename(file.filename(), StandardCharsets.UTF_8)
                .build()
                .toString();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.content());
    }
}