package com.bookstore.audit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID>,
        JpaSpecificationExecutor<AuditLog> {

    long countByActionAndCreatedAtGreaterThanEqual(String action, Instant since);

    long countByCreatedAtGreaterThanEqual(Instant since);

    /** Số thao tác thất bại trong khoảng (V54). */
    long countByStatusAndCreatedAtGreaterThanEqual(String status, Instant since);

    /**
     * Số thao tác <b>ghi dữ liệu</b> trong khoảng: bản ghi business (sách, đơn, voucher…)
     * hoặc request có phương thức ghi (POST/PUT/PATCH/DELETE) không có bản ghi business.
     *
     * <p>Cách này loại đúng {@code GET}/{@code HEAD} — trước đây thẻ "Thao tác ghi dữ liệu"
     * đếm cả {@code action = 'REQUEST'} nên một lượt duyệt trang cũng tính là thao tác ghi.
     * Nhóm đăng nhập tách riêng ở các thẻ bên cạnh nên cũng không đếm vào đây.
     */
    @Query("select count(a) from AuditLog a where a.createdAt >= :since "
            + "and (a.action is null "
            + "or a.action not in ('REQUEST', 'ACCESS', 'LOGIN_SUCCESS', 'LOGIN_FAILED', 'LOGOUT') "
            + "or (a.action = 'REQUEST' and a.method is not null "
            + "and upper(a.method) not in ('GET', 'HEAD')))")
    long countDataWritesSince(@Param("since") Instant since);

    /** Top hành động phổ biến trong khoảng thời gian (cho trang tổng quan). */
    @Query("select a.action as action, count(a) as total from AuditLog a where a.createdAt >= :since group by a.action order by total desc")
    List<ActionCount> countGroupByActionSince(@Param("since") Instant since);

    /** Nhóm tài nguyên bị tác động nhiều nhất trong khoảng thời gian (V54). */
    @Query("select a.resource as resource, count(a) as total from AuditLog a where a.createdAt >= :since and a.resource is not null group by a.resource order by total desc")
    List<ResourceCount> countGroupByResourceSince(@Param("since") Instant since);

    /**
     * Xoá dòng nhật ký cũ vượt quá giới hạn của từng chủ sở hữu, giữ lại
     * {@code maxPerOwner} dòng mới nhất.
     *
     * <p>Chủ sở hữu theo thứ tự {@code user_id} → {@code email} → {@code ip}. Cần
     * gom cả nhóm không có {@code user_id} vì {@code loginFailed} luôn ghi
     * {@code user_id = null} (xem {@code AuditService#loginFailed}), còn request
     * khách ẩn danh thì không đăng nhập. Chỉ cap theo {@code user_id} sẽ để nhóm
     * đó phình vô hạn.
     *
     * <p>Miễn trừ vĩnh viễn nhóm tài nguyên {@code exemptResource} (AUTH): đăng nhập
     * sai, đổi mật khẩu, khoá tài khoản là dấu vết tấn công, mất là mất luôn.
     *
     * <p>Một lần chạy chỉ xoá tối đa {@code batchSize} dòng trên toàn bảng, lấy
     * theo dòng cũ nhất trước. Giới hạn tổng thay vì giới hạn mỗi chủ sở hữu là để
     * lần chạy đầu tiên sau khi triển khai tránh một câu DELETE quá nặng, nhưng vẫn
     * dọn được nền cũ nhanh (mỗi đêm một lượt) thay vì phải chờ nhiều đêm.
     *
     * @return số dòng đã xoá
     */
    @Modifying
    @Transactional
    @Query(value = """
            DELETE FROM audit_logs
            WHERE ctid IN (
                SELECT victim.ctid
                FROM (
                    SELECT al.ctid, al.created_at,
                           row_number() OVER (
                               PARTITION BY COALESCE(al.user_id::text,
                                                     'E:' || lower(btrim(al.email)),
                                                     'I:' || coalesce(al.ip, ''))
                               ORDER BY al.created_at DESC, al.id DESC) AS rn
                    FROM audit_logs al
                    WHERE al.resource IS DISTINCT FROM :exemptResource
                ) victim
                WHERE victim.rn > :maxPerOwner
                ORDER BY victim.created_at ASC
                LIMIT :batchSize
            )
            """, nativeQuery = true)
    int deleteRowsOverPerOwnerLimit(@Param("maxPerOwner") int maxPerOwner,
                                    @Param("batchSize") int batchSize,
                                    @Param("exemptResource") String exemptResource);

    interface ActionCount {

        String getAction();

        long getTotal();
    }

    interface ResourceCount {

        String getResource();

        long getTotal();
    }
}
