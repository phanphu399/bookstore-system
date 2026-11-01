package com.bookstore.banner;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface BannerRepository extends JpaRepository<Banner, UUID> {

    /**
     * Banner đang hiển thị cho khách: bật + trong cửa sổ thời gian (bắt đầu chưa tới,
     * kết thúc chưa qua), theo thứ tự sắp xếp. Admin listAll dùng findAll để thấy cả
     * banner tắt/hết hạn.
     */
    @Query("select b from Banner b "
            + "where b.active = true "
            + "and (b.startsAt is null or b.startsAt <= :now) "
            + "and (b.endsAt is null or b.endsAt > :now) "
            + "order by b.sortOrder asc, b.createdAt asc")
    List<Banner> findVisible(@Param("now") Instant now);

    List<Banner> findAllByOrderBySortOrderAscCreatedAtAsc();

    /** Tăng lượt hiển thị (V78); trả 0 nếu banner không tồn tại. */
    @Modifying
    @Query("update Banner b set b.viewCount = b.viewCount + 1 where b.id = :id")
    int incrementViewCount(@Param("id") UUID id);

    /** Tăng lượt bấm CTA (V78); trả 0 nếu banner không tồn tại. */
    @Modifying
    @Query("update Banner b set b.clickCount = b.clickCount + 1 where b.id = :id")
    int incrementClickCount(@Param("id") UUID id);
}
