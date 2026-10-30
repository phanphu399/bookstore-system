package com.bookstore.audit;

import java.time.Instant;
import java.util.List;

/**
 * Tổng quan nhật ký hoạt động trong khoảng thời gian (mặc định 24h).
 * <p>
 * V54 đổi nghĩa các số liệu: {@code accesses}/{@code adminActions} của bản cũ chỉ
 * toàn "số request" nên không giúp quản trị. Nay là số lần đăng nhập/đăng xuất, số
 * thao tác ghi dữ liệu, số thao tác thất bại, kèm nhóm tài nguyên bị tác động nhiều nhất.
 */
public record AuditSummaryResponse(
        long total, long logins, long loginFailed, long logouts,
        long changes, long failures, Instant since,
        List<AuditLogRepository.ActionCount> topActions,
        List<AuditLogRepository.ResourceCount> topResources) {
}
