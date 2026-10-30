package com.bookstore.audit;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.bookstore.common.dto.PageResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@RestController
@RequestMapping("/api/admin/audit-logs")
@Tag(name = "Audit Logs", description = "Nhật ký hoạt động người dùng (admin)")
public class AuditLogAdminController {

    private final AuditLogQueryService auditLogQueryService;

    public AuditLogAdminController(AuditLogQueryService auditLogQueryService) {
        this.auditLogQueryService = auditLogQueryService;
    }

    @Operation(summary = "Tra cứu/phân trang nhật ký hoạt động")
    @GetMapping
    public PageResponse<AuditLogResponse> search(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String resource,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return auditLogQueryService.search(query, action, resource, status, from, to, page, size);
    }

    /**
     * Xuất CSV đúng bộ lọc đang xem (tối đa {@link AuditLogQueryService#MAX_EXPORT_ROWS}
     * dòng). Xuất ở server để không giới hạn 20 dòng/trang như bảng trên giao diện.
     */
    @Operation(summary = "Xuất CSV nhật ký hoạt động theo bộ lọc")
    @GetMapping(value = "/export", produces = "text/csv; charset=UTF-8")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String resource,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1000") int limit) {
        List<AuditLogResponse> rows = auditLogQueryService
                .searchForExport(query, action, resource, status, from, to, limit);
        StringBuilder csv = new StringBuilder();
        csv.append('\uFEFF');
        csv.append(csvRow("Thời điểm", "Email", "Mã người dùng", "Hoạt động", "Nhóm", "Kết quả",
                "Mô tả", "Phương thức", "Đường dẫn", "IP",
                "Trình duyệt", "Hệ điều hành", "Thiết bị",
                "User-Agent", "Request ID", "Chi tiết", "Mô tả hành động"));
        for (AuditLogResponse log : rows) {
            csv.append(csvRow(
                    log.createdAt() == null ? "" : log.createdAt().toString(),
                    log.email(),
                    log.userId() == null ? "" : log.userId().toString(),
                    log.action(),
                    log.resource(),
                    log.status(),
                    log.description(),
                    log.method(),
                    log.path(),
                    log.ip(),
                    log.browser(),
                    log.os(),
                    log.device(),
                    log.userAgent(),
                    log.requestId(),
                    log.metadata(),
                    log.actionLabel()));
        }
        byte[] body = csv.toString().getBytes(StandardCharsets.UTF_8);
        String filename = "nhat-ky-hoat-dong-"
                + DateTimeFormatter.ofPattern("yyyyMMdd-HHmm").withZone(ZoneId.systemDefault())
                .format(Instant.now()) + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(body);
    }

    private String csvRow(String... cells) {
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                row.append(',');
            }
            row.append(csvCell(cells[i]));
        }
        return row.append("\r\n").toString();
    }

    /** Escape theo RFC 4180 để tiếng Việt và dấu phẩy trong mô tả không làm hỏng CSV. */
    private String csvCell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        // String.matches yêu cầu khớp TOÀN BỘ chuỗi nên không dùng ở đây — phải dò từng ký tự.
        boolean needQuote = false;
        for (int i = 0; i < value.length() && !needQuote; i++) {
            char c = value.charAt(i);
            needQuote = c == ',' || c == '"' || c == '\r' || c == '\n';
        }
        return needQuote ? '"' + value.replace("\"", "\"\"") + '"' : value;
    }

    @Operation(summary = "Tổng quan nhật ký trong khoảng thời gian (mặc định 24h)")
    @GetMapping("/summary")
    public AuditSummaryResponse summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant since) {
        return auditLogQueryService.summary(since);
    }
}
