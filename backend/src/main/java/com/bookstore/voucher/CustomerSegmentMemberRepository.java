package com.bookstore.voucher;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/** Thành viên của các phân khúc (V46). */
public interface CustomerSegmentMemberRepository
        extends JpaRepository<CustomerSegmentMember, CustomerSegmentMember.Key> {

    /** Các phân khúc mà khách đang thuộc — dùng để đánh giá quy tắc allow/deny. */
    @Query("select m.id.segmentId from CustomerSegmentMember m where m.id.userId = :userId")
    List<UUID> findSegmentIdsByUser(@Param("userId") UUID userId);

    @Query("select m.id.userId from CustomerSegmentMember m where m.id.segmentId = :segmentId")
    List<UUID> findUserIdsBySegment(@Param("segmentId") UUID segmentId);

    long countByIdSegmentId(UUID segmentId);
}