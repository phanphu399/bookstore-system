package com.bookstore.voucher;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Một dòng hàng mô tả tối thiểu để tính voucher.
 *
 * <p>Không dùng thẳng {@code OrderItem} vì voucher calculator cũng chạy ở màn hình
 * "xem trước giảm giá" khi chưa có đơn nào — lúc đó dữ liệu đến từ giỏ hàng.
 *
 * @param bookId     mã sách (dùng cho phạm vi BOOK và phân tách bản giảm BUY_X_GET_Y)
 * @param categoryId danh mục (phạm vi CATEGORY)
 * @param authorId   tác giả (phạm vi AUTHOR)
 * @param unitPrice  giá một bản tại thời điểm xét — đã gồm giảm giá sản phẩm nếu có
 * @param quantity   số lượng mua
 */
public record VoucherLine(
        UUID bookId,
        UUID categoryId,
        UUID authorId,
        BigDecimal unitPrice,
        int quantity
) {

    /** Tiền của dòng này. */
    public BigDecimal subtotal() {
        if (unitPrice == null || quantity <= 0) {
            return BigDecimal.ZERO;
        }
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    /** Dựng từ {@code OrderItem} đã persist (luồng tạo đơn). */
    public static VoucherLine from(com.bookstore.order.OrderItem item) {
        if (item == null || item.getBook() == null) {
            return null;
        }
        var book = item.getBook();
        return new VoucherLine(
                book.getId(),
                book.getCategory() == null ? null : book.getCategory().getId(),
                book.getAuthor() == null ? null : book.getAuthor().getId(),
                item.getUnitPrice(),
                item.getQuantity());
    }
}