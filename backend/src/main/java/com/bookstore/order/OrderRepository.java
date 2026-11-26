package com.bookstore.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID>, JpaSpecificationExecutor<Order> {

    @EntityGraph(attributePaths = "items")
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findWithItemsById(@Param("id") UUID id);

    @EntityGraph(attributePaths = "items")
    @Query("select o from Order o where o.id = :id and o.userId = :userId")
    Optional<Order> findWithItemsByIdAndUserId(@Param("id") UUID id, @Param("userId") UUID userId);

    /**
     * Đọc đơn kèm khoá ghi PESSIMISTIC_WRITE — dùng cho đường huỷ/đổi trạng thái.
     * Không khoá thì hai request huỷ cùng lúc đều đọc thấy trạng thái chưa huỷ, cùng
     * nhau chạy {@code restock()} → tồn kho bị hoàn về mức quá mức (tồn kho ảo).
     */
    @EntityGraph(attributePaths = "items")
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findWithItemsByIdForUpdate(@Param("id") UUID id);

    /** Như trên nhưng kèm kiểm tra chủ sở hữu (đường khách huỷ đơn của mình). */
    @EntityGraph(attributePaths = "items")
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id and o.userId = :userId")
    Optional<Order> findWithItemsByIdAndUserIdForUpdate(@Param("id") UUID id,
                                                        @Param("userId") UUID userId);

    /**
     * Danh sách đơn của khách có phân trang.
     *
     * <p>CỐ TÌNH không gắn {@code @EntityGraph} cho {@code items}: fetch collection kèm
     * {@code setMaxResults} buộc Hibernate nạp TOÀN BỘ đơn + items vào RAM rồi mới cắt trang
     * ("firstResult/maxResults specified with collection fetch; applying in memory", HHH90003004)
     * — bị gọi dồn dập là OOM. {@code items}/{@code items.book} được nạp theo lô nhờ
     * {@code hibernate.default_batch_fetch_size} nên vẫn tránh N+1 mà phân trang chạy ở DB.
     */
    Page<Order> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);


    /**
     * Kiểm tra user đã đặt mua sách này (có đơn chứa sách, không phải CANCELLED)
     * → unlock viết đánh giá (docs/03 UC-REV-01).
     */
    @Query("select count(oi) > 0 from OrderItem oi join oi.order o "
            + "where o.userId = :userId and oi.book.id = :bookId "
            + "and o.status <> :excludedStatus")
    boolean userOrderedBook(@Param("userId") UUID userId, @Param("bookId") UUID bookId,
                            @Param("excludedStatus") OrderStatus excludedStatus);

    long countByStatus(OrderStatus status);

    /**
     * Khách đã từng có đơn chưa — nguồn cho mã {@code first_order_only}.
     *
     * <p>Cố tình không loại trừ CANCELLED: khách đã huỷ đơn vẫn KHÔNG còn là "khách mới"
     * theo đúng nghĩa marketing, và nếu tính khác thì họ có thể dùng mã welcome vô hạn lần
     * bằng cách huỷ rồi đặt lại.
     */
    @Query("select count(o) > 0 from Order o where o.userId = :userId")
    boolean existsAnyOrderByUser(@Param("userId") UUID userId);

    /**
     * Bản loại trừ chính đơn đang xử lý — dùng khi áp mã {@code first_order_only} trong
     * lúc checkout, vì đơn đó đã được persist trước để gắn {@code orderId}.
     */
    @Query("select count(o) > 0 from Order o where o.userId = :userId and (:excludedId is null or o.id <> :excludedId)")
    boolean existsAnyOrderByUserExcluding(@Param("userId") UUID userId,
                                          @Param("excludedId") UUID excludedId);

    /** Số đơn của khách (mọi trạng thái) — hiển thị ở trang quản trị phân khúc. */
    long countByUserId(UUID userId);

    /**
     * Tổng tiền các đơn DELIVERED của một khách — nguồn tính {@code users.total_spent}
     * (hạng thành viên, V59). Đơn huỷ/đang giao không tính.
     */
    @Query("select coalesce(sum(o.totalAmount), 0) from Order o "
            + "where o.userId = :userId and o.status = :deliveredStatus")
    BigDecimal totalDeliveredByUser(@Param("userId") UUID userId,
                                    @Param("deliveredStatus") OrderStatus deliveredStatus);

    /**
     * Khách vãng lai đã từng đặt đơn qua SĐT này chưa — dùng cho mã
     * {@code first_order_only} khi không có tài khoản. So sánh theo SĐT đã chuẩn hoá
     * (chỉ chữ số) để "0912 345 678" và "+84912345678" là cùng một số.
     *
     * <p>Cố tình tách 2 method thay vì {@code (:excludedId is null or ...)} như JPQL:
     * query native truyền tham số null sẽ khiến PostgreSQL không biết kiểu cột.
     */
    @Query(value = "select count(o) > 0 from orders o "
            + "where regexp_replace(o.shipping_phone, '[^0-9]', '', 'g') = :phone",
            nativeQuery = true)
    boolean existsAnyOrderByPhone(@Param("phone") String phone);

    /** Như trên nhưng bỏ qua một đơn cụ thể (đơn đang checkout). */
    @Query(value = "select count(o) > 0 from orders o "
            + "where regexp_replace(o.shipping_phone, '[^0-9]', '', 'g') = :phone "
            + "and o.id <> :excludedId", nativeQuery = true)
    boolean existsAnyOrderByPhoneExcluding(@Param("phone") String phone,
                                           @Param("excludedId") UUID excludedId);

    /**
     * Tra cứu đơn của khách vãng lai bằng mã đơn (unique). Mã đơn sinh kèm chuỗi ngẫu
     * nhiên và được kiểm tra trùng lúc tạo nên chỉ cần mã là đủ (không cần SĐT).
     *
     * <p>Bắt buộc là JPQL: Hibernate 6.6 từ chối {@code @EntityGraph} trên query native
     * ("A native SQL query cannot use EntityGraphs") — nếu để native thì gọi tới đâu
     * lỗi 500 tới đó.
     */
    @EntityGraph(attributePaths = "items")
    @Query("select o from Order o where o.orderNumber = :orderNumber")
    Optional<Order> findByOrderNumber(@Param("orderNumber") String orderNumber);

    /** Kiểm tra mã đơn đã tồn tại — dùng ngay lúc sinh mã để chắc chắn không trùng. */
    boolean existsByOrderNumber(String orderNumber);

    /**
     * Đơn tạo theo khoá chống trùng (V79) — trả lại đơn cũ khi client gửi lặp
     * (double-submit/retry) thay vì tạo đơn mới.
     */
    @EntityGraph(attributePaths = "items")
    @Query("select o from Order o where o.idempotencyKey = :key")
    Optional<Order> findWithItemsByIdempotencyKey(@Param("key") String key);

    /**
     * Khoá theo khoá chống trùng trước khi kiểm tra/tạo đơn. Hai request cùng khoá sẽ bị
     * tuần tự hoá: request sau đợi request trước commit rồi mới thấy đơn đã tồn tại,
     * thay vì cả hai cùng insert và một cái dính unique index trả 409.
     */
    @Query(value = "select pg_advisory_xact_lock(hashtextextended(:key, 0))", nativeQuery = true)
    Object lockIdempotencyKey(@Param("key") String key);

    /**
     * Id các đơn còn PENDING theo phương thức thanh toán, tạo trước mốc thời gian — dùng cho
     * scheduler tự huỷ đơn chuyển khoản chưa thanh toán quá hạn. Chỉ lấy id (scalar, không
     * fetch collection) nên {@code setMaxResults} chạy ở DB, không nạp toàn bộ vào bộ nhớ.
     */
    @Query("select o.id from Order o where o.status = :status and o.paymentMethod = :method "
            + "and o.createdAt < :before order by o.createdAt asc")
    List<UUID> findExpirableOrderIds(@Param("status") OrderStatus status,
                                     @Param("method") PaymentMethod method,
                                     @Param("before") Instant before,
                                     Pageable pageable);

    /**
     * Id đơn theo trạng thái hiện tại, chuyển sang trạng thái đó trước mốc {@code before}.
     * {@code updatedAt} được Hibernate cập nhật mỗi lần đổi trạng thái nên là mốc tính delay
     * của dịch vụ giao hàng tự động. Chỉ lấy id nên giới hạn được đẩy xuống DB.
     */
    @Query("select o.id from Order o where o.status = :status and o.updatedAt < :before "
            + "order by o.updatedAt asc")
    List<UUID> findShippingCandidateIds(@Param("status") OrderStatus status,
                                        @Param("before") Instant before,
                                        Pageable pageable);


    @Query("select coalesce(sum(o.totalAmount), 0) from Order o where o.status in :statuses")
    BigDecimal totalRevenue(@Param("statuses") Collection<OrderStatus> statuses);

    @Query("select count(o) from Order o where o.createdAt >= :from")
    long countCreatedSince(@Param("from") Instant from);

    /**
     * Id các đơn mới nhất (chỉ id, không fetch collection) nên {@code setMaxResults} chạy ngay
     * ở DB — tránh HHH90003004/OOM khi bảng đơn phình to.
     */
    @Query("select o.id from Order o order by o.createdAt desc")
    List<UUID> findRecentOrderIds(Pageable pageable);

    /**
     * Nạp đầy đủ {@code items}/{@code items.book} cho đúng tập id mới nhất. Không có
     * {@code setMaxResults} nên fetch collection an toàn; giữ thứ tự mới nhất trước.
     */
    @Query("select o from Order o where o.id in :ids order by o.createdAt desc")
    @EntityGraph(attributePaths = {"items", "items.book"})
    List<Order> findWithItemsByIdIn(@Param("ids") Collection<UUID> ids);

    /**
     * Danh sách đơn cho trang quản trị chạy qua {@code Specification} động nên khai báo lại
     * {@code findAll} ở đây.
     *
     * <p>CỐ TÌNH không gắn {@code @EntityGraph} cho {@code items} khi phân trang: fetch
     * collection + {@code setMaxResults} khiến Hibernate nạp toàn bộ kết quả vào RAM rồi cắt
     * trang (HHH90003004 → OOM khi bị spam). {@code items} và {@code items.book} được nạp theo
     * lô bằng {@code hibernate.default_batch_fetch_size} nên vẫn tránh N+1 (trang 20 dòng chỉ
     * tốn thêm 1–2 query theo lô thay vì hơn 200 query).
     */
    @Override
    Page<Order> findAll(Specification<Order> spec, Pageable pageable);

    /**
     * Số bản đã bán của từng cuốn sách trong danh sách id (đơn đã xác nhận) — dùng để gắn
     * {@code soldCount} thật vào danh sách/chi tiết sách. Sách chưa bán trả về 0.
     */
    @Query("select oi.book.id, coalesce(sum(oi.quantity), 0) "
            + "from OrderItem oi join oi.order o "
            + "where oi.book.id in :bookIds and o.status in :statuses "
            + "group by oi.book.id")
    List<Object[]> unitsSoldByBookIds(@Param("bookIds") List<UUID> bookIds,
                                      @Param("statuses") Collection<OrderStatus> statuses);

    /** Số bản đã bán của một cuốn sách (đơn đã xác nhận). */
    @Query("select coalesce(sum(oi.quantity), 0) from OrderItem oi join oi.order o "
            + "where oi.book.id = :bookId and o.status in :statuses")
    long unitsSoldOfBook(@Param("bookId") UUID bookId,
                         @Param("statuses") Collection<OrderStatus> statuses);

    /** (createdAt, totalAmount) của các đơn đã xác nhận kể từ :from — dùng dựng chuỗi doanh thu theo ngày. */
    @Query("select o.createdAt, o.totalAmount from Order o "
            + "where o.status in :statuses and o.createdAt >= :from")
    List<Object[]> revenueSeriesSince(@Param("statuses") Collection<OrderStatus> statuses,
                                      @Param("from") Instant from);

    @Query("select coalesce(sum(o.totalAmount), 0) from Order o "
            + "where o.status in :statuses and o.createdAt >= :from and o.createdAt < :to")
    BigDecimal revenueBetween(@Param("statuses") Collection<OrderStatus> statuses,
                              @Param("from") Instant from, @Param("to") Instant to);

    /**
     * Sách bán chạy gom theo {@code bookId} (không theo tên — hai cuốn trùng tên phải tách biệt).
     * Trả về {@code [bookId, bookTitle, revenue, unitsSold]}.
     *
     * <p>Cố ý tách khỏi truy vấn top bán chạy <b>toàn thời gian</b> thay vì dùng
     * {@code (:from is null or ...)}:
     * Hibernate không suy luận được kiểu của tham số null trong biểu thức đó và PostgreSQL báo
     * "could not determine data type of parameter".
     */
    @Query("""
            select b.id, b.title, coalesce(sum(oi.subtotal), 0), coalesce(sum(oi.quantity), 0)
            from OrderItem oi
            join oi.order o
            join oi.book b
            where o.status in :statuses and o.createdAt >= :from
            group by b.id, b.title
            order by coalesce(sum(oi.subtotal), 0) desc
            """)
    List<Object[]> topSellersSince(@Param("statuses") Collection<OrderStatus> statuses,
                                   @Param("from") Instant from, Pageable pageable);

    /** Số đơn theo từng trạng thái — cấu trúc thật của toàn bộ đơn hàng, không phải mẫu 5 đơn gần nhất. */
    @Query("select o.status, count(o) from Order o group by o.status")
    List<Object[]> countGroupedByStatus();
}