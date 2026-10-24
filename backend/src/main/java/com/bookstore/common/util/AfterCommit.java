package com.bookstore.common.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Chạy một việc sau khi transaction hiện tại đã commit.
 *
 * <p>Dùng cho I/O chậm (gửi email SMTP, HTTP) nằm trong service {@code @Transactional}:
 * chạy trong lúc transaction còn mở thì mỗi lời gọi giữ một kết nối PostgreSQL suốt
 * thời gian chờ mạng — với pool nhỏ (production 5–10 kết nối) chỉ vài lời gửi email
 * song song là cạn pool, toàn bộ request chờ 30s rồi lỗi
 * "Connection is not available, request timed out".
 *
 * <p>Quy ước: dựng sẵn nội dung (đọc entity, render dữ liệu) trong transaction, truyền
 * vào đây một {@link Runnable} chỉ việc gửi — không đọc entity nào sau khi commit.
 *
 * <p>Nếu không có transaction đang mở thì chạy ngay lập tức. Lỗi được nuốt và log
 * ERROR: việc chạy sau commit không được làm hỏng request đã thành công
 * (xem {@code EmailService} — gửi lỗi vốn đã chỉ log, không ném ra ngoài).
 */
public final class AfterCommit {

    private static final Logger log = LoggerFactory.getLogger(AfterCommit.class);

    private AfterCommit() {
    }

    /** Đăng ký chạy {@code action} sau khi commit; chạy ngay nếu không có transaction. */
    public static void run(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            execute(action);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                execute(action);
            }
        });
    }

    private static void execute(Runnable action) {
        try {
            action.run();
        } catch (Exception ex) {
            log.error("Việc chạy sau commit thất bại: {}", ex.getMessage(), ex);
        }
    }
}
