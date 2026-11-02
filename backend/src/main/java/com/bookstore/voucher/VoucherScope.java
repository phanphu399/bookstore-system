package com.bookstore.voucher;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Một mục phạm vi áp dụng của voucher (V45): giới hạn mã theo danh mục / sách / tác giả.
 *
 * <p>Đúng một trong {@code categoryId} / {@code bookId} / {@code authorId} khác null —
 * ràng buộc {@code voucher_scopes_one_target_check} chốt ở DB.
 *
 * <p>Không extend {@link com.bookstore.common.domain.BaseEntity} vì bảng này được thêm
 * cột {@code created_at/updated_at} bằng {@code DEFAULT now()}, không cần timestamp
 * phía Hibernate sinh ra.
 */
@Entity
@Table(name = "voucher_scopes")
public class VoucherScope {

    @Id
    private UUID id;

    @Column(name = "voucher_id", nullable = false)
    private UUID voucherId;

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(name = "book_id")
    private UUID bookId;

    @Column(name = "author_id")
    private UUID authorId;

    protected VoucherScope() {
    }

    private VoucherScope(UUID voucherId, UUID categoryId, UUID bookId, UUID authorId) {
        this.id = UUID.randomUUID();
        this.voucherId = voucherId;
        this.categoryId = categoryId;
        this.bookId = bookId;
        this.authorId = authorId;
    }

    public static VoucherScope ofCategory(UUID voucherId, UUID categoryId) {
        return new VoucherScope(voucherId, categoryId, null, null);
    }

    public static VoucherScope ofBook(UUID voucherId, UUID bookId) {
        return new VoucherScope(voucherId, null, bookId, null);
    }

    public static VoucherScope ofAuthor(UUID voucherId, UUID authorId) {
        return new VoucherScope(voucherId, null, null, authorId);
    }

    public UUID getId() {
        return id;
    }

    public UUID getVoucherId() {
        return voucherId;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public UUID getBookId() {
        return bookId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    /** Loại phạm vi, suy ra từ cột nào khác null. */
    public VoucherScopeType type() {
        if (categoryId != null) {
            return VoucherScopeType.CATEGORY;
        }
        if (bookId != null) {
            return VoucherScopeType.BOOK;
        }
        return VoucherScopeType.AUTHOR;
    }
}