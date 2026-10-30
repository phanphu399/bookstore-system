package com.bookstore.audit;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Một dòng nhật ký hoạt động trả về admin (V54 thêm resource/status/description và
 * userAgent — trước đó entity có nhưng response không trả nên admin không xem được).
 * <p>
 * {@code targetType}/{@code targetId} là gợi ý để mở thẳng bản ghi gốc: các service
 * ghi kèm mã định danh vào metadata (vd {@code orderId=...}, {@code bookId=...}) nên
 * bộ lọc ở đây bóc ra để admin bấm một cái là tới đơn/sách liên quan, không phải tự
 * dò trong danh sách.
 */
public record AuditLogResponse(
        UUID id, UUID userId, String email, String action, String resource,
        String status, String description, String method,
        String path, String ip, String userAgent, String requestId, String metadata,
        Instant createdAt, String targetType, String targetId,
        String actionLabel, String browser, String os, String device) {

    /** Khóa trong metadata → loại tài nguyên tương ứng. */
    private static final Map<String, String> TARGET_TYPES = Map.ofEntries(
            Map.entry("orderId", "ORDER"),
            Map.entry("bookId", "BOOK"),
            Map.entry("voucherId", "VOUCHER"),
            Map.entry("categoryId", "CATEGORY"),
            Map.entry("authorId", "AUTHOR"),
            Map.entry("publisherId", "PUBLISHER"),
            Map.entry("reviewId", "REVIEW"),
            Map.entry("conversationId", "AI"));

    private static final Pattern TARGET_PATTERN = Pattern.compile(
            "(bookId|orderId|voucherId|categoryId|authorId|publisherId|reviewId|conversationId)=([0-9a-fA-F-]{36})");

    public static AuditLogResponse from(AuditLog log) {
        String[] target = extractTarget(log.getMetadata());
        UserAgentParser.ClientInfo client = UserAgentParser.parse(log.getUserAgent());
        return new AuditLogResponse(
                log.getId(),
                log.getUserId(),
                log.getEmail(),
                log.getAction(),
                log.getResource(),
                log.getStatus(),
                AuditDescription.describe(log.getResource(), log.getAction(), log.getDescription(),
                        log.getMethod(), log.getPath()),
                log.getMethod(),
                log.getPath(),
                log.getIp(),
                log.getUserAgent(),
                log.getRequestId(),
                log.getMetadata(),
                log.getCreatedAt(),
                target[0],
                target[1],
                AuditDescription.label(log.getResource(), log.getAction(), log.getMethod(), log.getPath()),
                client.browser(),
                client.os(),
                client.device());
    }

    /**
     * Lấy mã định danh đứng đầu trong metadata — mã đó đầu là bản ghi mà admin vừa thao tác.
     *
     * @return {loại tài nguyên, mã định danh} hoặc {null, null} nếu metadata không có mã nào. */
    private static String[] extractTarget(String metadata) {
        if (metadata == null || metadata.isBlank()) {
            return new String[] { null, null };
        }
        Matcher matcher = TARGET_PATTERN.matcher(metadata);
        if (!matcher.find()) {
            return new String[] { null, null };
        }
        return new String[] { TARGET_TYPES.get(matcher.group(1)), matcher.group(2) };
    }
}
