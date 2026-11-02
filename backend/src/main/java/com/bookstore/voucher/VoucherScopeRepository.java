package com.bookstore.voucher;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Truy vấn phạm vi áp dụng của voucher (V45). */
public interface VoucherScopeRepository extends JpaRepository<VoucherScope, UUID> {

    /** Phạm vi của một mã; rỗng = áp cho toên bộ mặt hàng. */
    List<VoucherScope> findByVoucherId(UUID voucherId);

    /** Phạm vi của nhiều mã — một lần truy vấn khi dựng danh sách admin. */
    List<VoucherScope> findByVoucherIdIn(List<UUID> voucherIds);

    /** Một mã có phạm vi hạn chế hay không — quyết định dùng tổng đơn hay eligible subtotal. */
    boolean existsByVoucherId(UUID voucherId);

    /** Xoá sạch phạm vi khi sửa mã (FK cascade đã lo handle bản ghi con). */
    void deleteByVoucherId(UUID voucherId);
}