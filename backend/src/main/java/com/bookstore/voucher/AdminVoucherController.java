package com.bookstore.voucher;

import com.bookstore.common.dto.PageResponse;
import com.bookstore.voucher.dto.BulkVoucherActionRequest;
import com.bookstore.voucher.dto.BulkVoucherResultResponse;
import com.bookstore.voucher.dto.CloneVoucherRequest;
import com.bookstore.voucher.dto.SetFeaturedRequest;
import com.bookstore.voucher.dto.VoucherDetailResponse;
import com.bookstore.voucher.dto.VoucherResponse;
import com.bookstore.voucher.dto.VoucherUpsertRequest;
import com.bookstore.voucher.dto.VoucherUsageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Quản lý mã giảm giá (admin, docs/03 UC-ADM-04).
 *
 * <p>Các endpoint được nhóm theo việc admin làm thật: dựng & sửa mã, bật/tắt hàng loạt,
 * nhân bản chiến dịch, đọc số liệu, quản lý phí vận chuyển và phân khúc khách hàng.
 */
@RestController
@RequestMapping("/api/admin/vouchers")
@Tag(name = "Admin", description = "Thông báo & mã giảm giá quản trị (ADMIN, dashboard:view)")
public class AdminVoucherController {

    private final VoucherService voucherService;
    private final VoucherAdminQueryService adminQueryService;
    private final VoucherSegmentService segmentService;
    private final com.bookstore.order.ShippingSettingsService shippingService;

    public AdminVoucherController(VoucherService voucherService,
                                  VoucherAdminQueryService adminQueryService,
                                  VoucherSegmentService segmentService,
                                  com.bookstore.order.ShippingSettingsService shippingService) {
        this.voucherService = voucherService;
        this.adminQueryService = adminQueryService;
        this.segmentService = segmentService;
        this.shippingService = shippingService;
    }

    // ------------------------------------------------------ Danh sách & chi tiết

    @Operation(summary = "Tìm kiếm/phân trang mã giảm giá (admin)")
    @GetMapping
    public PageResponse<VoucherResponse> search(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) VoucherType type,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return voucherService.search(query, type, active, status, page, size);
    }

    @Operation(summary = "KPI tổng quan cho trang quản lý voucher")
    @GetMapping("/overview")
    public VoucherAdminQueryService.Overview overview() {
        return adminQueryService.overview();
    }

    @Operation(summary = "Xem chi tiết mã giảm giá kèm phạm vi, phân khúc, số liệu (admin)")
    @GetMapping("/{id}")
    public VoucherDetailResponse get(@PathVariable UUID id) {
        return adminQueryService.detail(id);
    }

    // ------------------------------------------------------ Tạo / sửa / xoá

    @Operation(summary = "Tạo mã giảm giá (admin)")
    @PostMapping
    public ResponseEntity<VoucherDetailResponse> create(@Valid @RequestBody VoucherUpsertRequest request) {
        Voucher created = voucherService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(adminQueryService.detail(created.getId()));
    }

    @Operation(summary = "Cập nhật mã giảm giá (admin)")
    @PutMapping("/{id}")
    public VoucherDetailResponse update(@PathVariable UUID id,
                                        @Valid @RequestBody VoucherUpsertRequest request) {
        voucherService.update(id, request);
        return adminQueryService.detail(id);
    }

    @Operation(summary = "Bật hoạt động mã giảm giá (admin)")
    @PostMapping("/{id}/activate")
    public VoucherDetailResponse activate(@PathVariable UUID id) {
        voucherService.setActive(id, true);
        return adminQueryService.detail(id);
    }

    @Operation(summary = "Khoá mã giảm giá (admin)")
    @PostMapping("/{id}/deactivate")
    public VoucherDetailResponse deactivate(@PathVariable UUID id) {
        voucherService.setActive(id, false);
        return adminQueryService.detail(id);
    }

    @Operation(summary = "Nhân bản mã giảm giá để tạo chiến dịch mới (admin)")
    @PostMapping("/{id}/clone")
    public ResponseEntity<VoucherDetailResponse> clone(@PathVariable UUID id,
                                                       @RequestBody(required = false) CloneVoucherRequest request) {
        Voucher created = voucherService.clone(id, request == null ? null : request.code());
        return ResponseEntity.status(HttpStatus.CREATED).body(adminQueryService.detail(created.getId()));
    }

    @Operation(summary = "Xoá mã giảm giá chưa dùng (admin)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        voucherService.delete(id);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------ Thao tác hàng loạt

    @Operation(summary = "Bật/tắt/gia hạn hàng loạt (admin)")
    @PostMapping("/bulk")
    public BulkVoucherResultResponse bulk(@Valid @RequestBody BulkVoucherActionRequest request) {
        return adminQueryService.bulk(request);
    }

    // ------------------------------------------------------ Số liệu

    @Operation(summary = "Thống kê sử dụng mã giảm giá (admin)")
    @GetMapping("/{id}/stats")
    public VoucherAdminQueryService.Stats stats(@PathVariable UUID id) {
        return adminQueryService.stats(id);
    }

    @Operation(summary = "Diễn biến dùng mã theo ngày (admin)")
    @GetMapping("/{id}/series")
    public List<VoucherAdminQueryService.UsagePoint> series(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "30") int days) {
        return adminQueryService.series(id, days);
    }

    @Operation(summary = "Lịch sử sử dụng mã giảm giá (admin)")
    @GetMapping("/{id}/usages")
    public PageResponse<VoucherUsageResponse> usages(@PathVariable UUID id,
                                                     @RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return voucherService.listUsages(id, page, size);
    }

    // ------------------------------------------------------ Phân khúc khách hàng

    @Operation(summary = "Danh sách phân khúc khách hàng kèm số thành viên (admin)")
    @GetMapping("/segments")
    public List<VoucherSegmentService.SegmentSummary> segments() {
        return segmentService.listSegments();
    }

    @Operation(summary = "Tạo phân khúc khách hàng (admin)")
    @PostMapping("/segments")
    public ResponseEntity<VoucherSegmentService.SegmentSummary> createSegment(
            @Valid @RequestBody VoucherSegmentService.SegmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(segmentService.create(request));
    }

    @Operation(summary = "Sửa phân khúc khách hàng (admin)")
    @PutMapping("/segments/{segmentId}")
    public VoucherSegmentService.SegmentSummary updateSegment(
            @PathVariable UUID segmentId,
            @Valid @RequestBody VoucherSegmentService.SegmentRequest request) {
        return segmentService.update(segmentId, request);
    }

    @Operation(summary = "Xoá phân khúc khách hàng (admin)")
    @DeleteMapping("/segments/{segmentId}")
    public ResponseEntity<Void> deleteSegment(@PathVariable UUID segmentId) {
        segmentService.delete(segmentId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Gán khách vào phân khúc (admin)")
    @PostMapping("/segments/{segmentId}/members")
    public VoucherSegmentService.SegmentSummary assignMembers(
            @PathVariable UUID segmentId,
            @RequestBody List<UUID> userIds) {
        return segmentService.assignMembers(segmentId, userIds);
    }

    @Operation(summary = "Gỡ khách khỏi phân khúc (admin)")
    @DeleteMapping("/segments/{segmentId}/members")
    public VoucherSegmentService.SegmentSummary removeMembers(
            @PathVariable UUID segmentId,
            @RequestBody List<UUID> userIds) {
        return segmentService.removeMembers(segmentId, userIds);
    }

    // ------------------------------------------------------ Vận chuyển

    @Operation(summary = "Đọc cấu hình phí vận chuyển (admin)")
    @GetMapping("/shipping")
    public com.bookstore.order.ShippingSettingsService.ShippingSettingsResponse shipping() {
        return shippingService.getSettings();
    }

    @Operation(summary = "Cập nhật cấu hình phí vận chuyển (admin)")
    @PutMapping("/shipping")
    public com.bookstore.order.ShippingSettingsService.ShippingSettingsResponse updateShipping(
            @Valid @RequestBody com.bookstore.order.ShippingSettingsService.ShippingSettingsRequest request) {
        return shippingService.update(request);
    }

    // ------------------------------------------------------ Ghim trang chủ

    @Operation(summary = "Ghim/bỏ ghim mã giảm giá lên Flash Sale trang chủ (admin)")
    @PatchMapping("/{id}/featured")
    public VoucherDetailResponse setFeatured(@PathVariable UUID id,
                                             @Valid @RequestBody SetFeaturedRequest request) {
        voucherService.setFeatured(id, request.featured(), request.featuredLabel());
        return adminQueryService.detail(id);
    }
}