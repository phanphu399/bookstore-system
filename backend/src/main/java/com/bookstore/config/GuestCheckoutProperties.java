package com.bookstore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình chống spam đặt hàng khách vãng lai — đọc từ env, không hard-code.
 *
 * <p>Gồm 4 nhóm: chống double-submit (min-fill-millis cho timing), giới hạn tần suất theo IP,
 * Cloudflare Turnstile (thích ứng) và tự huỷ đơn chuyển khoản quá hạn. Mọi giá trị đều có
 * mặc định an toàn nên app vẫn boot khi thiếu cấu hình.
 */
@ConfigurationProperties(prefix = "app.guest-checkout")
public record GuestCheckoutProperties(
        Long minFillMillis,
        RateLimit rateLimit,
        Turnstile turnstile,
        Expire expire
) {
    /** Thời gian điền form tối thiểu (ms) — submit nhanh hơn coi là bot. */
    public static final long DEFAULT_MIN_FILL_MILLIS = 3000L;

    public GuestCheckoutProperties {
        if (minFillMillis == null || minFillMillis < 0) {
            minFillMillis = DEFAULT_MIN_FILL_MILLIS;
        }
        if (rateLimit == null) {
            rateLimit = new RateLimit(null, null, null, null);
        }
        if (turnstile == null) {
            turnstile = new Turnstile(null, null, null, null, null);
        }
        if (expire == null) {
            expire = new Expire(null, null, null);
        }
    }

    /** Giới hạn số đơn khách vãng lai theo IP. */
    public record RateLimit(
            Boolean enabled,
            Integer perIpPerHour,
            Integer perIpPerDay,
            Integer maxTrackedIps
    ) {
        public RateLimit {
            if (enabled == null) {
                enabled = Boolean.TRUE;
            }
            if (perIpPerHour == null || perIpPerHour <= 0) {
                perIpPerHour = 10;
            }
            if (perIpPerDay == null || perIpPerDay <= 0) {
                perIpPerDay = 30;
            }
            if (maxTrackedIps == null || maxTrackedIps <= 0) {
                maxTrackedIps = 50_000;
            }
        }
    }

    /**
     * Cloudflare Turnstile. Mặc định TẮT; bật bằng {@code TURNSTILE_ENABLED=true} + secret key.
     * Ở chế độ thích ứng ({@code alwaysChallenge=false}), chỉ thách thức khi IP đã vượt
     * {@code softThreshold} đơn trong giờ — không làm phiền khách bình thường.
     */
    public record Turnstile(
            Boolean enabled,
            Boolean alwaysChallenge,
            Integer softThreshold,
            String secretKey,
            String verifyUrl
    ) {
        private static final String DEFAULT_VERIFY_URL =
                "https://challenges.cloudflare.com/turnstile/v0/siteverify";

        public Turnstile {
            if (enabled == null) {
                enabled = Boolean.FALSE;
            }
            if (alwaysChallenge == null) {
                alwaysChallenge = Boolean.FALSE;
            }
            if (softThreshold == null || softThreshold < 0) {
                softThreshold = 5;
            }
            if (secretKey == null) {
                secretKey = "";
            } else {
                secretKey = secretKey.trim();
            }
            if (verifyUrl == null || verifyUrl.isBlank()) {
                verifyUrl = DEFAULT_VERIFY_URL;
            }
        }
    }

    /** Tự huỷ đơn chuyển khoản còn PENDING quá hạn (chưa thanh toán) + hoàn kho. */
    public record Expire(
            Boolean enabled,
            Integer bankTransferHours,
            String cron
    ) {
        public Expire {
            if (enabled == null) {
                enabled = Boolean.TRUE;
            }
            if (bankTransferHours == null || bankTransferHours <= 0) {
                bankTransferHours = 24;
            }
            if (cron == null || cron.isBlank()) {
                cron = "0 */15 * * * *";
            }
        }
    }
}
