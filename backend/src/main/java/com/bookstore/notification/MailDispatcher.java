package com.bookstore.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Gửi email thông báo bất đồng bộ trên thread riêng.
 *
 * <p>Email được dựng sẵn trong transaction (đọc entity) rồi đăng ký chạy sau commit qua
 * {@code AfterCommit}. Nếu chạy trên chính thread request, một lần SMTP/Brevo treo sẽ giữ
 * thread Tomcat suốt 10–30s — dưới tải/spam sẽ cạn thread. Đẩy sang executor giúp nhả thread
 * request ngay sau khi trả kết quả.
 *
 * <p>Hàng đợi có chặn trên: khi quá tải, email bị bỏ (log ERROR) thay vì phình bộ nhớ hoặc
 * chặn request. Đặt {@code app.mail.async=false} (vd profile test) để chạy đồng bộ.
 */
@Component
public class MailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(MailDispatcher.class);

    private final boolean async;
    private final ExecutorService executor;

    public MailDispatcher(@Value("${app.mail.async:true}") boolean async) {
        this.async = async;
        if (async) {
            this.executor = new ThreadPoolExecutor(
                    1, 4, 60L, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(500),
                    runnable -> {
                        Thread thread = new Thread(runnable, "mail-dispatch");
                        thread.setDaemon(true);
                        return thread;
                    },
                    (runnable, pool) ->
                            log.error("Hàng đợi gửi email đầy — bỏ qua một email thông báo."));
        } else {
            this.executor = null;
        }
    }

    /** Chạy {@code task} gửi email: bất đồng bộ nếu bật, ngược lại chạy ngay (đồng bộ). */
    public void dispatch(Runnable task) {
        if (!async || executor == null) {
            task.run();
            return;
        }
        executor.execute(task);
    }
}
