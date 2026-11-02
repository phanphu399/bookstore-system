package com.bookstore.order;

import com.bookstore.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Ghi chú nội bộ của nhân viên theo đơn (V53).
 *
 * <p>Khác hẳn {@link Order#getNote()} là lời nhắn khách gõ lúc đặt hàng: ghi chú
 * này là kênh bàn giao giữa các ca (kho đóng gói, chăm sóc khách, kế toán) và
 * không bao giờ hiển thị cho khách. Vì vậy ta lưu thêm {@code authorEmail} để
 * đọc lại được ai ghi kể cả khi tài khoản đã bị xoá.
 */
@Entity
@Table(name = "order_internal_notes")
public class OrderInternalNote extends BaseEntity {

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "author_id")
    private UUID authorId;

    @Column(name = "author_email", length = 255)
    private String authorEmail;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    protected OrderInternalNote() {
    }

    public OrderInternalNote(UUID orderId, UUID authorId, String authorEmail, String content) {
        this.orderId = orderId;
        this.authorId = authorId;
        this.authorEmail = authorEmail;
        this.content = content;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public void setAuthorId(UUID authorId) {
        this.authorId = authorId;
    }

    public String getAuthorEmail() {
        return authorEmail;
    }

    public void setAuthorEmail(String authorEmail) {
        this.authorEmail = authorEmail;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
