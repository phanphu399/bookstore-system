package com.bookstore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình dọn nhật ký cũ (bảng {@code audit_logs}).
 *
 * <p>Nguyên tắc: mỗi "chủ sở hữu" một dòng nhật ký chỉ được giữ
 * {@code maxLogsPerUser} dòng mới nhất. Chủ sở hữu được xác định theo thứ tự
 * {@code user_id} → {@code email} → {@code ip}; nhóm tài nguyên AUTH
 * (đăng nhập, đổi mật khẩu, khoá tài khoản) được miễn trừ vĩnh viễn.
 *
 * <p>Vì sao phải gom theo {@code email}/{@code ip} mà chỉ cap theo
 * {@code user_id} là không đủ: {@code AuditService.loginFailed} ghi
 * {@code user_id = null} cho mọi lần đăng nhập sai (kể cả email có tồn tại),
 * và request của khách ẩn danh cũng không có {@code user_id}. Cap theo
 * {@code user_id} sẽ bỏ sót nhóm này — nhóm đông nhất và là nhóm chứa log
 * tấn công, không được phình vô hạn.
 */
@ConfigurationProperties(prefix = "audit.retention")
public record AuditRetentionProperties(
        Boolean enabled,
        Integer maxLogsPerUser,
        Integer batchSize
) {

    public AuditRetentionProperties {
        if (enabled == null) {
            enabled = true;
        }
        if (maxLogsPerUser == null || maxLogsPerUser < 1) {
            maxLogsPerUser = 2000;
        }
        // Số dòng xoá tối đa cho MỘT lần chạy trên toàn bảng, lấy dòng cũ nhất
        // trước. Mặc định lớn để lần chạy đầu dọn gần sạch nền cũ, nhưng vẫn để
        // giảm được nếu bảng lệch nhiều và muốn câu DELETE nhẹ hơn.
        if (batchSize == null || batchSize < 1) {
            batchSize = 50000;
        }
    }
}