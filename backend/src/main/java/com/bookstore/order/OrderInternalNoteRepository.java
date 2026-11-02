package com.bookstore.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Ghi chú nội bộ theo đơn (V53). */
public interface OrderInternalNoteRepository extends JpaRepository<OrderInternalNote, UUID> {

    /** Mới nhất trước — đúng thứ tự nhân viên muốn đọc khi mở đơn. */
    List<OrderInternalNote> findByOrderIdOrderByCreatedAtDesc(UUID orderId);

    long countByOrderId(UUID orderId);
}
