package com.bookstore.audit;

import com.bookstore.common.dto.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Tra cứu nhật ký hoạt động cho admin (docs/03 UC-ADM-05, docs/12-security.md §10, V54).
 * <p>
 * V54 bổ sung bộ lọc theo nhóm tài nguyên và kết quả, cho tìm kiếm tự do phủ thêm
 * {@code description}/{@code action}/{@code metadata} — admin tìm "sửa sách", "khoá
 * tài khoản", "đơn hàng" đều ra kết quả thay vì chỉ tìm được email/IP/đường dẫn.
 */
@Service
public class AuditLogQueryService {

    /** Trần số bản ghi cho một lần xuất CSV — một lần không kéo hết bảng về máy admin. */
    public static final int MAX_EXPORT_ROWS = 10_000;

    private final AuditLogRepository auditLogRepository;

    public AuditLogQueryService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> search(String query, String action, String resource,
                                                 String status, Instant from, Instant to,
                                                 int page, int size) {
        Specification<AuditLog> spec = buildSpec(query, action, resource, status, from, to);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(
                auditLogRepository.findAll(spec,
                        PageRequest.of(safePage - 1, safeSize,
                                Sort.by(Sort.Direction.DESC, "createdAt"))),
                AuditLogResponse::from);
    }

    /**
     * Nhật ký hoạt động của một người dùng cụ thể — dùng cho modal "Xem thông tin chi
     * tiết" ở trang Quản lý người dùng để admin thấy ngay khách đã làm gì, không
     * phải sang trang nhật ký rồi tự tìm theo email.
     */
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> searchByUser(UUID userId, String action, String resource,
                                                       String status, Instant from, Instant to,
                                                       int page, int size) {
        // Bộ lọc nhóm/kết quả/khoảng thời gian dùng chung với trang nhật ký để admin lọc
        // trong hộp thoại khớp kết quả với trang đầy đủ, chỉ khác ở chỗ cố định userId.
        Specification<AuditLog> byUser = (root, queryCriteria, cb) ->
                cb.equal(root.get("userId"), userId);
        Specification<AuditLog> spec = byUser.and(
                buildSpec(null, action, resource, status, from, to));
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 50);
        return PageResponse.from(
                auditLogRepository.findAll(spec,
                        PageRequest.of(safePage - 1, safeSize,
                                Sort.by(Sort.Direction.DESC, "createdAt"))),
                AuditLogResponse::from);
    }

    /**
     * Dữ liệu để xuất CSV: lấy tối đa {@code limit} bản ghi mới nhất theo đúng bộ lọc
     * đang xem. Có trần cứng để một lần xuất không kéo hết bảng về máy admin.
     */
    @Transactional(readOnly = true)
    public List<AuditLogResponse> searchForExport(String query, String action, String resource,
                                                  String status, Instant from, Instant to, int limit) {
        Specification<AuditLog> spec = buildSpec(query, action, resource, status, from, to);
        int safeLimit = Math.min(Math.max(limit, 1), MAX_EXPORT_ROWS);
        return auditLogRepository.findAll(spec,
                        PageRequest.of(0, safeLimit, Sort.by(Sort.Direction.DESC, "createdAt")))
                .stream()
                .map(AuditLogResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AuditSummaryResponse summary(Instant since) {
        Instant safeSince = since == null ? Instant.now().minusSeconds(24 * 3600) : since;
        long total = auditLogRepository.countByCreatedAtGreaterThanEqual(safeSince);
        long logins = auditLogRepository.countByActionAndCreatedAtGreaterThanEqual(
                AuditActions.LOGIN_SUCCESS, safeSince);
        long loginFailed = auditLogRepository.countByActionAndCreatedAtGreaterThanEqual(
                AuditActions.LOGIN_FAILED, safeSince);
        long logouts = auditLogRepository.countByActionAndCreatedAtGreaterThanEqual(
                AuditActions.LOGOUT, safeSince);
        long changes = auditLogRepository.countDataWritesSince(safeSince);
        long failures = auditLogRepository.countByStatusAndCreatedAtGreaterThanEqual(
                AuditActions.STATUS_FAILED, safeSince);
        List<AuditLogRepository.ActionCount> top = auditLogRepository.countGroupByActionSince(safeSince);
        List<AuditLogRepository.ResourceCount> topResources =
                auditLogRepository.countGroupByResourceSince(safeSince);
        return new AuditSummaryResponse(total, logins, loginFailed, logouts, changes,
                failures, safeSince, top, topResources);
    }

    private Specification<AuditLog> buildSpec(String query, String action, String resource,
                                              String status, Instant from, Instant to) {
        return (root, queryCriteria, cb) -> {
            jakarta.persistence.criteria.Predicate predicate = cb.conjunction();
            if (StringUtils.hasText(query)) {
                String like = "%" + query.trim().toLowerCase() + "%";
                predicate = cb.and(predicate, cb.or(
                        cb.like(cb.lower(root.get("email")), like),
                        cb.like(cb.lower(root.get("action")), like),
                        cb.like(cb.lower(root.get("description")), like),
                        cb.like(cb.lower(root.get("metadata")), like),
                        cb.like(cb.lower(root.get("path")), like),
                        cb.like(cb.lower(root.get("ip")), like),
                        // Ô tìm kiếm ghi rõ "hoặc request-id" nên cột này phải tham gia,
                        // nếu không nút "Tìm log cùng request" không tìm ra gì.
                        cb.like(cb.lower(root.get("requestId")), like)));
            }
            if (StringUtils.hasText(action) && !"ALL".equalsIgnoreCase(action)) {
                predicate = cb.and(predicate, cb.equal(root.get("action"), action.trim().toUpperCase()));
            }
            if (StringUtils.hasText(resource) && !"ALL".equalsIgnoreCase(resource)) {
                predicate = cb.and(predicate, cb.equal(root.get("resource"), resource.trim().toUpperCase()));
            }
            if (StringUtils.hasText(status) && !"ALL".equalsIgnoreCase(status)) {
                predicate = cb.and(predicate, cb.equal(root.get("status"), status.trim().toUpperCase()));
            }
            if (from != null) {
                predicate = cb.and(predicate, cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicate = cb.and(predicate, cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            return predicate;
        };
    }
}
