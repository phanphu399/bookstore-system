package com.bookstore.audit;

import com.bookstore.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Dọn nhật ký cũ: mỗi chủ sở hữu giữ N dòng mới nhất, nhóm AUTH miễn trừ.
 *
 * <p>Dùng bản ghi thật trong Testcontainers thay vì mock để kiểm tra cả câu SQL
 * {@code row_number() ... DELETE ... USING}, vì đây là phần dễ sai nhất: xoá nhầm
 * chiều là mất log mới thay vì log cũ.
 *
 * <p>Quy ước dữ liệu: {@code age} = số phút trước thời điểm chạy, nên
 * <b>age nhỏ là log mới</b>. {@code metadata} lưu {@code age} để assert dễ đọc.
 */
@TestPropertySource(properties = {
        "audit.retention.max-logs-per-user=5",
        "audit.retention.batch-size=5"
})
class AuditRetentionSchedulerTest extends AbstractIntegrationTest {

    @Autowired
    private AuditRetentionScheduler scheduler;

    @Autowired
    private AuditLogRepository repository;

    private UUID userId;

    @BeforeEach
    void clean() {
        jdbc.update("delete from audit_logs");
        userId = jdbc.queryForObject(
                "select id from users where deleted = false order by created_at limit 1", UUID.class);
    }

    @Test
    @DisplayName("Cap theo user: giữ 5 dòng mới nhất, xoá 3 dòng cũ nhất")
    void capsPerUserKeepingNewest() {
        for (int age = 1; age <= 8; age++) {
            insertForUser(userId, age, "SHOP");
        }

        scheduler.purgeOldLogs();

        assertThat(countForUser(userId)).isEqualTo(5);
        // age 1..5 là 5 dòng mới nhất; age 6..8 phải bị xoá.
        assertThat(newestAgeForUser(userId)).isEqualTo(1);
        assertThat(oldestAgeForUser(userId)).isEqualTo(5);
    }

    @Test
    @DisplayName("Không cap nhóm AUTH: đăng nhập sai không bị xoá dù vượt giới hạn")
    void authRowsAreNeverDeleted() {
        for (int age = 1; age <= 9; age++) {
            insertForUser(userId, age, "AUTH");
        }

        scheduler.purgeOldLogs();

        assertThat(countForUser(userId)).isEqualTo(9);
    }

    @Test
    @DisplayName("Miễn trừ AUTH không làm nhóm của user được tính thêm sức chứa")
    void authExemptionDoesNotInflateTheUserGroup() {
        for (int age = 1; age <= 9; age++) {
            insertForUser(userId, age, "AUTH");
        }
        for (int age = 1; age <= 8; age++) {
            insertForUser(userId, age, "SHOP");
        }

        scheduler.purgeOldLogs();

        // 9 dòng AUTH giữ nguyên + 5 dòng SHOP mới nhất.
        assertThat(countForUser(userId)).isEqualTo(14);
        assertThat(countForUserAndResource(userId, "SHOP")).isEqualTo(5);
        assertThat(countForUserAndResource(userId, "AUTH")).isEqualTo(9);
    }

    @Test
    @DisplayName("user_id NULL: gom theo email, mỗi email một nhóm riêng")
    void nullUserGroupedByEmail() {
        for (int age = 1; age <= 7; age++) {
            insertAnonymous("khach@example.com", age, "SHOP");
        }
        for (int age = 1; age <= 2; age++) {
            insertAnonymous("khach2@example.com", age, "SHOP");
        }

        scheduler.purgeOldLogs();

        assertThat(countForEmail("khach@example.com")).isEqualTo(5);
        assertThat(countForEmail("khach2@example.com")).isEqualTo(2);
    }

    @Test
    @DisplayName("user_id NULL: không có email thì gom theo IP")
    void nullUserWithoutEmailGroupedByIp() {
        for (int age = 1; age <= 7; age++) {
            insertAnonymousAtIp("10.0.0.7", age, "SHOP");
        }
        for (int age = 1; age <= 2; age++) {
            insertAnonymousAtIp("10.0.0.8", age, "SHOP");
        }

        scheduler.purgeOldLogs();

        assertThat(countForIp("10.0.0.7")).isEqualTo(5);
        assertThat(countForIp("10.0.0.8")).isEqualTo(2);
    }

    @Test
    @DisplayName("Chạy lại nhiều lần không xoá thêm dòng nào")
    void idempotentAcrossRuns() {
        for (int age = 1; age <= 8; age++) {
            insertForUser(userId, age, "SHOP");
        }

        scheduler.purgeOldLogs();
        scheduler.purgeOldLogs();
        scheduler.purgeOldLogs();

        assertThat(countForUser(userId)).isEqualTo(5);
    }

    @Test
    @DisplayName("Bảng rỗng thì chạy không nổ")
    void emptyTableIsSafe() {
        scheduler.purgeOldLogs();

        assertThat(jdbc.queryForObject("select count(*) from audit_logs", Long.class)).isZero();
    }

    @Test
    @DisplayName("batchSize giới hạn tổng số dòng xoá mỗi lần chạy, ưu tiên dòng cũ nhất")
    void batchSizeBoundsOneRunAndPrefersOldest() {
        for (int age = 1; age <= 8; age++) {
            insertForUser(userId, age, "SHOP");
        }
        // maxPerOwner=1, batch=2 -> chỉ xoá 2 dòng cũ nhất (age 8 rồi age 7).
        int deleted = repository.deleteRowsOverPerOwnerLimit(
                1, 2, AuditActions.RESOURCE_AUTH);

        assertThat(deleted).isEqualTo(2);
        assertThat(countForUser(userId)).isEqualTo(6);
        assertThat(oldestAgeForUser(userId)).isEqualTo(6);
    }

    // ------------------------------------------------------------------
    // helper: age = số phút trước "bây giờ", nên age nhỏ là log mới
    // ------------------------------------------------------------------

    private void insertForUser(UUID ownerId, int age, String resource) {
        jdbc.update("""
                insert into audit_logs (id, user_id, email, action, resource, status, description,
                                        metadata, created_at)
                values (?, ?, ?, 'REQUEST', ?, 'SUCCESS', 'test', ?, now() - (? || ' minutes')::interval)
                """,
                UUID.randomUUID(), ownerId, "user@example.com", resource, String.valueOf(age), age);
    }

    private void insertAnonymous(String email, int age, String resource) {
        jdbc.update("""
                insert into audit_logs (id, user_id, email, action, resource, status, description,
                                        metadata, created_at)
                values (?, null, ?, 'REQUEST', ?, 'SUCCESS', 'test', ?, now() - (? || ' minutes')::interval)
                """,
                UUID.randomUUID(), email, resource, String.valueOf(age), age);
    }

    private void insertAnonymousAtIp(String ip, int age, String resource) {
        jdbc.update("""
                insert into audit_logs (id, user_id, email, action, resource, status, description,
                                        ip, metadata, created_at)
                values (?, null, null, 'REQUEST', ?, 'SUCCESS', 'test', ?, ?, now() - (? || ' minutes')::interval)
                """,
                UUID.randomUUID(), resource, ip, String.valueOf(age), age);
    }

    private long countForUser(UUID ownerId) {
        return jdbc.queryForObject("select count(*) from audit_logs where user_id = ?",
                Long.class, ownerId);
    }

    private long countForUserAndResource(UUID ownerId, String resource) {
        return jdbc.queryForObject(
                "select count(*) from audit_logs where user_id = ? and resource = ?",
                Long.class, ownerId, resource);
    }

    private long countForEmail(String email) {
        return jdbc.queryForObject("select count(*) from audit_logs where email = ?",
                Long.class, email);
    }

    private long countForIp(String ip) {
        return jdbc.queryForObject("select count(*) from audit_logs where ip = ?", Long.class, ip);
    }

    private int newestAgeForUser(UUID ownerId) {
        return ageOf(ownerId, "min(metadata::int)");
    }

    private int oldestAgeForUser(UUID ownerId) {
        return ageOf(ownerId, "max(metadata::int)");
    }

    private int ageOf(UUID ownerId, String aggregate) {
        return jdbc.queryForObject("select " + aggregate + " from audit_logs where user_id = ?",
                Integer.class, ownerId);
    }
}