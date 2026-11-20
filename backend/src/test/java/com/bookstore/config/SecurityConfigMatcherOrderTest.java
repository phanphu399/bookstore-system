package com.bookstore.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chốt chặn lỗi thứ tự matcher trong {@link SecurityConfig}.
 *
 * <p>Spring Security dùng matcher khớp <b>đầu tiên</b> và các requestMatcher được
 * đánh giá theo đúng thứ tự khai báo. Nếu {@code /api/admin/email-templates/**}
 * nằm sau {@code /api/admin/**} thì nó không bao giờ được dùng: mọi request template
 * sẽ bị bắt bởi {@code /api/admin/**} và bị đòi quyền {@code dashboard:view} —
 * quyền đúng khác với {@code notification:manage} mà API khai báo.
 *
 * <p>Test này đọc trực tiếp file nguồn nên không cần Docker.
 */
class SecurityConfigMatcherOrderTest {

    private static final Path CONFIG =
            Path.of("src", "main", "java", "com", "bookstore", "config", "SecurityConfig.java");

    private static String source() throws IOException {
        assertThat(CONFIG).as("không tìm thấy %s (phải chạy test từ thư mục backend)", CONFIG).exists();
        return Files.readString(CONFIG, StandardCharsets.UTF_8);
    }

    @Test
    void emailTemplatesMatcherMustBeDeclaredBeforeGenericAdminMatcher() throws IOException {
        String text = source();

        int emailTemplates = text.indexOf("/api/admin/email-templates/**");
        int genericAdmin = text.indexOf("\"/api/admin/**\"");

        assertThat(emailTemplates).as("thiếu matcher /api/admin/email-templates/**").isGreaterThanOrEqualTo(0);
        assertThat(genericAdmin).as("thiếu matcher /api/admin/**").isGreaterThanOrEqualTo(0);
        assertThat(emailTemplates)
                .as("/api/admin/email-templates/** phải khai TRƯỚC /api/admin/**, nếu không sẽ bị matcher kia nuốt mất")
                .isLessThan(genericAdmin);
    }

    @Test
    void emailTemplatesEndpointRequiresNotificationManageAuthority() throws IOException {
        String text = source();

        int matcherLine = text.indexOf(".requestMatchers(\"/api/admin/email-templates/**\")");
        assertThat(matcherLine).isGreaterThanOrEqualTo(0);

        String line = text.substring(matcherLine, text.indexOf('\n', matcherLine));
        assertThat(line).contains("hasAuthority(\"notification:manage\")");
    }
}
