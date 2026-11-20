package com.bookstore.voucher;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Truy vấn phân khúc khách hàng (V46). */
public interface CustomerSegmentRepository extends JpaRepository<CustomerSegment, UUID> {

    boolean existsByNameIgnoreCase(String name);

    List<CustomerSegment> findByBuildModeOrderByNameAsc(String buildMode);

    /** Các phân khúc mà một khách đang thuộc. */
    @org.springframework.data.jpa.repository.Query(
            "select m.id.segmentId from CustomerSegmentMember m where m.id.userId = :userId")
List<UUID> findSegmentIdsByUserId(@org.springframework.data.repository.query.Param("userId") UUID userId);
}