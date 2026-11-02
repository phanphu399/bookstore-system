package com.bookstore.book;

import com.bookstore.author.Author;
import com.bookstore.category.Category;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.publisher.Publisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookRepository extends JpaRepository<Book, UUID>, JpaSpecificationExecutor<Book> {

    @EntityGraph(attributePaths = {"author", "publisher", "category"})
    @Query("select b from Book b where b.id = :id and b.deleted = false")
    Optional<Book> findAdminById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"author", "publisher", "category"})
    @Query("select b from Book b where b.id = :id and b.deleted = false and b.active = true")
    Optional<Book> findActiveById(@Param("id") UUID id);

    /**
     * Tải sách kèm author/publisher/category để dùng NGOÀI transaction
     * (worker index vector): quan hệ đã fetch sẵn nên entity detached vẫn đọc
     * được, không giữ kết nối PostgreSQL trong lúc gọi embedding/Qdrant.
     */
    @EntityGraph(attributePaths = {"author", "publisher", "category"})
    @Query("select b from Book b where b.id = :id")
    Optional<Book> findWithRelationsById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"author", "publisher", "category"})
    @Query("select b from Book b where b.slug = :slug and b.deleted = false")
    Optional<Book> findAdminBySlug(@Param("slug") String slug);

    @EntityGraph(attributePaths = {"author", "publisher", "category"})
    @Query("select b from Book b where b.slug = :slug and b.deleted = false and b.active = true")
    Optional<Book> findActiveBySlug(@Param("slug") String slug);

    @Query("select count(b) > 0 from Book b where b.isbn = :isbn and b.id <> :excludeId and b.deleted = false")
    boolean isbnExists(@Param("isbn") String isbn, @Param("excludeId") UUID excludeId);

    @Query("select count(b) > 0 from Book b where b.isbn = :isbn and b.deleted = false")
    boolean isbnExistsAny(@Param("isbn") String isbn);

    @Query("select b from Book b where b.category = :category and b.id <> :id "
            + "and b.deleted = false and b.active = true "
            + "order by b.createdAt desc")
    List<Book> findRelatedByCategory(@Param("category") Category category,
                                     @Param("id") UUID id, Pageable pageable);

    @Query(value = "select distinct b.* from books b "
            + "where b.deleted = false and b.active = true and b.id <> :id "
            + "and b.topics && cast(:topics as text[]) "
            + "order by b.created_at desc",
            nativeQuery = true)
    List<Book> findRelatedByTopics(@Param("topics") String[] topics, @Param("id") UUID id, Pageable pageable);

    @Query(value = "select b from Book b where b.syncStatus = :status and b.deleted = false")
    List<Book> findBySyncStatus(@Param("status") SyncStatus status);

    /** Id sách đủ điều kiện index/search (đang bán, chưa xoá) — dùng cho reindex toàn bộ. */
    @Query("select b.id from Book b where b.active = true and b.deleted = false")
    List<UUID> findEligibleIds();

    /** Id sách đang bán chưa được index vector hoặc index bị lỗi/chờ xử lý. */
    @Query("select b.id from Book b where b.active = true and b.deleted = false and (b.syncStatus is null or b.syncStatus <> 'COMPLETED')")
    List<UUID> findPendingEligibleIds();

    /**
     * Số sách đang bán nhưng chưa có vector (mới thêm, index lỗi hoặc đang chờ).
     *
     * <p>Đếm bằng query chính là điều kiện của {@link #findPendingEligibleIds()} để số
     * đếm và danh sách id re-index không bao giờ lệch nhau.
     */
    @Query("select count(b) from Book b where b.active = true and b.deleted = false "
            + "and (b.syncStatus is null or b.syncStatus <> 'COMPLETED')")
    long countPendingEligible();

    /** Nạp sách theo tập id từ kết quả vector; chỉ trả sách public còn hiệu lực. */
    @EntityGraph(attributePaths = {"author", "publisher", "category"})
    @Query("select b from Book b where b.id in :ids and b.active = true and b.deleted = false")
    List<Book> findActiveByIds(@Param("ids") java.util.Collection<UUID> ids);

    long countByActiveTrueAndDeletedFalse();

    long countByActiveTrueAndDeletedFalseAndQuantityLessThanEqual(int threshold);

    /** Sách sắp hết tồn kho (tồn tăng dần) — dùng cho cảnh báo dashboard. */
    @EntityGraph(attributePaths = {"category"})
    List<Book> findByActiveTrueAndDeletedFalseAndQuantityLessThanEqualOrderByQuantityAsc(int threshold,
                                                                                        Pageable pageable);

    long countBySyncStatusAndDeletedFalse(SyncStatus status);

    List<Book> findAllByAuthor(Author author);

    List<Book> findAllByPublisher(Publisher publisher);

    List<Book> findAllByCategory(Category category);

    /** Danh mục còn sách chưa xoá hay không (bỏ qua bản ghi đã xoá mềm cũ). */
    boolean existsByCategoryIdAndDeletedFalse(UUID categoryId);

    /**
     * Lấy + khoá hàng loạt theo thứ tự book_id để trừ tồn kho không deadlock (docs/06 §9).
     */
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Book b where b.id in :ids order by b.id")
    List<Book> findAllForUpdate(@Param("ids") java.util.Collection<java.util.UUID> ids);
}