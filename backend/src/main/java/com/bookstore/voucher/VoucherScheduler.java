package com.bookstore.voucher;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Việc bảo trì định kỳ cho voucher.
 *
 * <p>Không cần thư viện thêm — dùng {@code @Scheduled} của Spring.
 */
@Component
public class VoucherScheduler {

    private static final Logger log = LoggerFactory.getLogger(VoucherScheduler.class);

    private final VoucherRepository voucherRepository;
    private final UserVoucherRepository userVoucherRepository;
    private final CustomerSegmentSyncService segmentSyncService;

    public VoucherScheduler(VoucherRepository voucherRepository,
                            UserVoucherRepository userVoucherRepository,
                            CustomerSegmentSyncService segmentSyncService) {
        this.voucherRepository = voucherRepository;
        this.userVoucherRepository = userVoucherRepository;
        this.segmentSyncService = segmentSyncService;
    }

    /**
     * Khoá các mã đã hết hạn và bỏ ghim khỏi trang chủ.
     * Cron: mỗi 15 phút (giây 0 của phút 0, 15, 30, 45).
     *
     * <p>Chỉ xoá {@code active}, KHÔNG đụng {@code used_count} / {@code spent_amount}: nếu
     * xoá số liệu thì báo cáo hiệu quả chiến dịch sẽ mất sạch khi chiến dịch kết thúc.
     * Trạng thái "đã hết hạn" vốn đã được suy ra từ {@code expiresAt}.
     */
    @Scheduled(cron = "0 */15 * * * *")
    @Transactional
    public void deactivateExpiredVouchers() {
        int count = voucherRepository.deactivateExpired(Instant.now());
        if (count > 0) {
            log.info("[VoucherScheduler] Tự động khoá {} mã giảm giá đã hết hạn.", count);
        }
    }

    /**
     * Đánh dấu lượt mã trong ví đã quá hạn.
     *
     * <p>Không bắt buộc vì {@code UserVoucher.isUsableAt} đã tự chặn theo thời gian, nhưng
     * nếu không có job này thì badge ví vẫn đếm nhầm mã hết hạn là "đang có". Đọc ví đã
     * gọi {@code expireOverdue} theo lười, job này chỉ để số liệu đúng kể cả khi ví không
     * được mở.
     */
    @Scheduled(cron = "0 5 * * * *")
    @Transactional
    public void expireWalletEntries() {
        int count = userVoucherRepository.expireAllOverdue(UserVoucherStatus.EXPIRED, UserVoucherStatus.AVAILABLE, Instant.now());
        if (count > 0) {
            log.info("[VoucherScheduler] Đánh dấu {} lượt mã trong ví đã hết hạn.", count);
        }
    }

    /**
     * Đồng bộ thành viên phân khúc auto (Khách mới/Khách mua lại/Hạng ...) — lưới an toàn
     * sau mỗi lần đơn được tạo/giao trong ngày. Cron: 04:30 hằng ngày.
     */
    @Scheduled(cron = "0 30 4 * * *")
    @Transactional
    public void syncAutoSegments() {
        segmentSyncService.syncAll();
    }
}
