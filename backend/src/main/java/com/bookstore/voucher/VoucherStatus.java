package com.bookstore.voucher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Trạng thái vòng đời của một mã — SUY RA LÚC ĐỌC, không lưu trong DB.
 *
 * <p>Cố ý không thêm cột {@code status}: nếu lưu trạng thái thì sẽ có hai nguồn sự
 * thật ({@code active} và {@code status}) và chúng dễ lệch nhau. Thay vào đó admin
 * chỉ bật/tắt bằng {@code active}, còn lại suy ra từ thời gian và hạn mức.
 *
 * <p>Thứ tự ưu tiên trong {@link #of} cố ý đặt EXPIRED/EXHAUSTED trước PAUSED: một mã
 * đã hết hạn mà bị tạm dừng vẫn nên hiển thị là "đã hết hạn" vì đó là lý do không dùng
 * được, còn "tạm dừng" chỉ là trạng thái tạm thời của người quản trị.
 */
public enum VoucherStatus {
    /** Đã qua hạn. */
    EXPIRED,
    /** Hết lượt dùng hoặc hết ngân sách chi phí. */
    EXHAUSTED,
    /** Đã bật nhưng chưa tới {@code startsAt} — sẽ tự chạy khi đến giờ. */
    SCHEDULED,
    /** Admin đang tạm dừng. */
    PAUSED,
    /** Đang chạy và dùng được. */
    ACTIVE;

    /**
     * Suy ra trạng thái.
     *
     * @param now         thời điểm xét
     * @param active      admin có bật mã không
     * @param startsAt    thời điểm bắt đầu hiệu lực
     * @param expiresAt   thời điểm hết hạn
     * @param usageLimit  giới hạn lượt dùng (null = không giới hạn)
     * @param usedCount   số lượt đã dùng
     * @param budget      trần chi phí (null = không đặt trần)
     * @param spent       tổng chi phí đã dùng
     */
    public static VoucherStatus of(Instant now,
                                   boolean active,
                                   Instant startsAt,
                                   Instant expiresAt,
                                   Long usageLimit,
                                   long usedCount,
                                   BigDecimal budget,
                                   BigDecimal spent) {
        if (now.isAfter(expiresAt)) {
            return EXPIRED;
        }
        boolean exhausted = usageLimit != null && usedCount >= usageLimit
                || budget != null && spent.compareTo(budget) >= 0;
        if (exhausted) {
            return EXHAUSTED;
        }
        if (now.isBefore(startsAt)) {
            return SCHEDULED;
        }
        return active ? ACTIVE : PAUSED;
    }

    /** Trạng thái này có nhận mã mới / dùng được không. */
    public boolean usable() {
        return this == ACTIVE;
    }

    /** Còn số lượt không — mã không đặt trần thì luôn còn. */
    public boolean hasHardLimit() {
        return this == EXHAUSTED;
    }
}