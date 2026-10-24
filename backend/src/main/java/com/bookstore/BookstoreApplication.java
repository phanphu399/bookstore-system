package com.bookstore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.HashMap;
import java.util.Map;

/**
 * Smart Book Commerce AI — backend (Modular Monolith).
 *
 * <p>Entry point. Mọi module nằm trong package {@code com.bookstore.*}
 * theo kiến trúc: docs/05-architecture.md.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class BookstoreApplication {

    private static final Logger log = LoggerFactory.getLogger(BookstoreApplication.class);

    public static void main(String[] args) {
        System.setProperty("java.net.preferIPv4Stack", "true");
        System.setProperty("java.net.preferIPv4Addresses", "true");

        startStartupWatchdog();

        SpringApplication app = new SpringApplication(BookstoreApplication.class);
        app.addListeners((ApplicationListener<ApplicationEnvironmentPreparedEvent>) event -> {
            ConfigurableEnvironment env = event.getEnvironment();
            String rawUrl = env.getProperty("spring.datasource.url");
            if (rawUrl == null || rawUrl.isBlank()) {
                rawUrl = env.getProperty("DATABASE_URL");
            }

            Map<String, Object> overrideProps = new HashMap<>();

            if (rawUrl != null && !rawUrl.isBlank()) {
                String fixedUrl = rawUrl.trim();
                // If user provided a standard postgres:// or postgresql:// URL with embedded credentials (e.g. Render DATABASE_URL)
                if (fixedUrl.startsWith("postgres://") || fixedUrl.startsWith("postgresql://")) {
                    try {
                        java.net.URI dbUri = new java.net.URI(fixedUrl);
                        String userInfo = dbUri.getUserInfo();
                        if (userInfo != null && userInfo.contains(":")) {
                            String[] parts = userInfo.split(":", 2);
                            overrideProps.put("spring.datasource.username", parts[0]);
                            overrideProps.put("spring.datasource.password", parts[1]);
                        }
                        int dbPort = dbUri.getPort() == -1 ? 5432 : dbUri.getPort();
                        String dbPath = dbUri.getPath();
                        fixedUrl = "jdbc:postgresql://" + dbUri.getHost() + ":" + dbPort + dbPath;
                        if (dbUri.getQuery() != null && !dbUri.getQuery().isBlank()) {
                            fixedUrl += "?" + dbUri.getQuery();
                        }
                    } catch (Exception ignored) {
                        if (fixedUrl.startsWith("postgres://")) {
                            fixedUrl = "jdbc:postgresql://" + fixedUrl.substring("postgres://".length());
                        } else if (fixedUrl.startsWith("postgresql://")) {
                            fixedUrl = "jdbc:postgresql://" + fixedUrl.substring("postgresql://".length());
                        }
                    }
                } else if (fixedUrl.contains("jdbc:postgresql://")) {
                    fixedUrl = fixedUrl.substring(fixedUrl.indexOf("jdbc:postgresql://"));
                }

                // If user pasted trailing username or logs after the URL
                if (fixedUrl.contains("postgres.isqjwflgrjityeyelzbg")) {
                    fixedUrl = fixedUrl.substring(0, fixedUrl.indexOf("postgres.isqjwflgrjityeyelzbg")).trim();
                }

                // Supabase shared pooler (aws-<region>.pooler.supabase.com):
//  - :5432 = Session mode   -> recommended cho app persistent / ORM (Hibernate, Flyway)
//  - :6543 = Transaction mode -> chỉ dành cho serverless; listener này gây lỗi
//            "Remote host terminated the handshake" khi bật SSL từ cloud (Render).
// Luôn dùng Session mode (5432) theo hướng dẫn chính thức của Supabase.
if (fixedUrl.contains("pooler.supabase.com:6543")) {
    fixedUrl = fixedUrl.replace("pooler.supabase.com:6543", "pooler.supabase.com:5432");
}
// Session pooler hỗ trợ prepared statements -> bỏ tham số thừa chỉ dành cho transaction mode
fixedUrl = fixedUrl
        .replace("&sslfactory=org.postgresql.ssl.NonValidatingFactory", "")
        .replace("?sslfactory=org.postgresql.ssl.NonValidatingFactory", "")
        .replace("&prepareThreshold=0", "")
        .replace("?prepareThreshold=0", "");
if (fixedUrl.endsWith("?") || fixedUrl.endsWith("&")) {
    fixedUrl = fixedUrl.substring(0, fixedUrl.length() - 1);
}

// Nếu trỏ tới supabase, đảm bảo có sslmode (mặc định require; sslmode=require đã bỏ qua
// kiểm tra cert nên không cần dùng thêm sslfactory=NonValidatingFactory).
// Trên Render (RENDER=true), handshake TLS tới Supabase pooler bị chặn
// ("Remote host terminated the handshake" - chỉ fallback cho timeout/28000 trong pgjdbc 42.7.11),
// nên tự hạ xuống sslmode=disable để không gửi TLS. Local giữ nguyên require (TLS chạy tốt).
boolean onRender = "true".equalsIgnoreCase(env.getProperty("RENDER"));
if (fixedUrl.contains("supabase.com") || fixedUrl.contains("supabase.co")) {
    if (!fixedUrl.contains("sslmode=")) {
        fixedUrl += (fixedUrl.contains("?") ? "&" : "?") + (onRender ? "sslmode=disable" : "sslmode=require");
    } else if (onRender) {
        fixedUrl = fixedUrl.replaceAll("sslmode=(require|prefer|verify-full|verify-ca)", "sslmode=disable");
    }
}

                overrideProps.put("spring.datasource.url", fixedUrl);
            }

            String rawUser = env.getProperty("spring.datasource.username");
            if (rawUser != null && !rawUser.isBlank()) {
                String cleanUser = rawUser.trim();
                if (cleanUser.contains("postgres.isqjwflgrjityeyelzbg")) {
                    cleanUser = "postgres.isqjwflgrjityeyelzbg";
                } else if (cleanUser.contains("\n") || cleanUser.contains(" ") || cleanUser.contains("\t")) {
                    cleanUser = cleanUser.split("\\s+")[0];
                }
                overrideProps.put("spring.datasource.username", cleanUser);
            }

            String rawPass = env.getProperty("spring.datasource.password");
            if (rawPass != null && !rawPass.isBlank()) {
                String cleanPass = rawPass.trim();
                if (cleanPass.contains("Phanphu2026Db!")) {
                    cleanPass = "Phanphu2026Db!";
                }
                overrideProps.put("spring.datasource.password", cleanPass);
            }

            // No hardcoded fallback credentials for external databases. Use environment variables only.

            if (!overrideProps.isEmpty()) {
                env.getPropertySources().addFirst(new MapPropertySource("injectedDatasourceProps", overrideProps));
            }

            String finalUrl = env.getProperty("spring.datasource.url");
            String username = env.getProperty("spring.datasource.username");
            boolean hasPassword = env.getProperty("spring.datasource.password") != null && !env.getProperty("spring.datasource.password").isBlank();
            log.info("================================================================================");
            log.info("[DB-CONFIG] Resolved spring.datasource.url = {}", finalUrl);
            log.info("[DB-CONFIG] Resolved spring.datasource.username = {}", username);
            log.info("[DB-CONFIG] Resolved spring.datasource.password configured = {}", hasPassword);
            log.info("================================================================================");
        });

        app.run(args);
    }

    /**
     * Watchdog chẩn đoán (chỉ chạy trên Render): nếu app chưa sẵn sàng sau N giây
     * (mặc định 240s khi có env RENDER=true) thì in toàn bộ thread stack để biết
     * chính xác đoạn nào đang block trong lúc boot. Điều chỉnh bằng STARTUP_WATCHDOG_SECONDS.
     */
    private static void startStartupWatchdog() {
        int seconds = 0;
        String configured = System.getenv("STARTUP_WATCHDOG_SECONDS");
        if (configured != null && !configured.isBlank()) {
            try {
                seconds = Integer.parseInt(configured.trim());
            } catch (NumberFormatException ignored) {
                seconds = 0;
            }
        } else if ("true".equalsIgnoreCase(System.getenv("RENDER"))) {
            seconds = 240;
        }
        if (seconds <= 0) {
            return;
        }
        final int watchSeconds = seconds;
        Thread watchdog = new Thread(() -> {
            try {
                Thread.sleep(watchSeconds * 1000L);
            } catch (InterruptedException ex) {
                return;
            }
            int port = 8081;
            String portEnv = System.getenv("PORT");
            if (portEnv != null && !portEnv.isBlank()) {
                try {
                    port = Integer.parseInt(portEnv.trim());
                } catch (NumberFormatException ignored) {
                    port = 8081;
                }
            }
            boolean listening = false;
            try (java.net.Socket socket = new java.net.Socket()) {
                socket.connect(new java.net.InetSocketAddress("127.0.0.1", port), 2000);
                listening = true;
            } catch (Exception ignored) {
                listening = false;
            }
            if (listening) {
                log.info("STARTUP WATCHDOG: app đã lắng nghe port {} -> bỏ qua dump.", port);
                return;
            }
            log.error("=================== STARTUP WATCHDOG ===================");
            log.error("App chưa sẵn sàng sau {}s (port {} chưa mở). Dump toàn bộ thread stack:", watchSeconds, port);
            for (Map.Entry<Thread, StackTraceElement[]> entry : Thread.getAllStackTraces().entrySet()) {
                Thread thread = entry.getKey();
                StringBuilder sb = new StringBuilder();
                sb.append("Thread[").append(thread.getId()).append("]: ")
                        .append(thread.getName())
                        .append(" | state=").append(thread.getState())
                        .append(" | daemon=").append(thread.isDaemon())
                        .append('\n');
                for (StackTraceElement el : entry.getValue()) {
                    sb.append("    at ").append(el).append('\n');
                }
                log.error(sb.toString());
            }
            log.error("=================== END STARTUP WATCHDOG ===================");
        }, "startup-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }
}