package com.bookstore.auth;

import com.bookstore.common.exception.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Kiểm thử chống dò mật khẩu (docs/12 §7): khoá tạm theo email + theo IP. */
class LoginAttemptGuardTest {

    private static LoginAttemptGuard guard(boolean enabled, int maxAttempts) {
        return new LoginAttemptGuard(new LoginGuardProperties(enabled, maxAttempts, 15, 15, 100));
    }

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("Khoá tạm sau max lần sai liên tiếp → 429 TOO_MANY_LOGIN_ATTEMPTS")
    void locksAfterMaxAttempts() {
        LoginAttemptGuard guard = guard(true, 3);
        guard.recordFailure("a@b.com");
        guard.recordFailure("a@b.com");
        assertThatCode(() -> guard.checkAllowed("a@b.com")).doesNotThrowAnyException();

        guard.recordFailure("a@b.com");
        assertThatThrownBy(() -> guard.checkAllowed("a@b.com"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(api.getCode()).isEqualTo("TOO_MANY_LOGIN_ATTEMPTS");
                });
    }

    @Test
    @DisplayName("Đăng nhập thành công xoá bộ đếm của email")
    void successResetsCounter() {
        LoginAttemptGuard guard = guard(true, 3);
        guard.recordFailure("a@b.com");
        guard.recordFailure("a@b.com");
        guard.recordSuccess("a@b.com");
        guard.recordFailure("a@b.com");
        guard.recordFailure("a@b.com");
        assertThatCode(() -> guard.checkAllowed("a@b.com")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Khoá theo email độc lập giữa các tài khoản")
    void independentPerEmail() {
        LoginAttemptGuard guard = guard(true, 2);
        guard.recordFailure("a@b.com");
        guard.recordFailure("a@b.com");
        assertThatThrownBy(() -> guard.checkAllowed("a@b.com")).isInstanceOf(ApiException.class);
        assertThatCode(() -> guard.checkAllowed("c@d.com")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Tắt guard thì không bao giờ khoá")
    void disabledNeverLocks() {
        LoginAttemptGuard guard = guard(false, 1);
        for (int i = 0; i < 10; i++) {
            guard.recordFailure("a@b.com");
        }
        assertThatCode(() -> guard.checkAllowed("a@b.com")).doesNotThrowAnyException();
        assertThat(guard.trackedKeys()).isEmpty();
    }

    @Test
    @DisplayName("Khoá theo IP khi có request context (nhiều email cùng một IP)")
    void locksPerIp() {
        LoginAttemptGuard guard = guard(true, 3);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "203.0.113.9, 10.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        guard.recordFailure("a@b.com");
        guard.recordFailure("c@d.com");
        guard.recordFailure("e@f.com");

        assertThatThrownBy(() -> guard.checkAllowed("g@h.com"))
                .isInstanceOf(ApiException.class);
    }
}
