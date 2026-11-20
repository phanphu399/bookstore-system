package com.bookstore.notification;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test quy tắc nguồn nội dung: thiết kế trong code, câu chữ mặc định của từng đoạn văn,
 * bản ghi đè do admin lưu, validate khi lưu và khôi phục mặc định (docs/17 §3).
 */
@ExtendWith(MockitoExtension.class)
class EmailTemplateServiceTest {

    @Mock
    private EmailTemplateRepository repository;

    private EmailTemplateRenderer renderer;
    private EmailTemplateService service;

    @BeforeEach
    void setUp() {
        AppProperties appProperties = new AppProperties(
                new AppProperties.Cors(null),
                new AppProperties.Mail("no-reply@bookstore.test", "smtp", "",
                        "https://api.test/verify", "https://app.test/login?verified=1", 24,
                        "https://app.test/reset-password", "https://app.test"),
                new AppProperties.Google(null, null, null));
        renderer = new EmailTemplateRenderer();
        service = new EmailTemplateService(repository, renderer, appProperties);
    }

    // ------------------------------------------------------------------ nguồn nội dung

    @Test
    void usesCodeDefaultWhenNoOverrideRowExists() {
        when(repository.findAllByOrderByKeyAsc()).thenReturn(List.of());

        List<EmailTemplateService.Resolved> all = service.listAll();

        assertThat(all).hasSize(EmailTemplateKey.values().length);
        assertThat(all).allSatisfy(t -> assertThat(t.overridden()).isFalse());
        assertThat(all).extracting(EmailTemplateService.Resolved::key)
                .containsExactlyInAnyOrderElementsOf(
                        java.util.Arrays.stream(EmailTemplateKey.values()).map(EmailTemplateKey::key).toList());
    }

    @Test
    void loadsDesignFromClasspathForDefaultTemplate() {
        when(repository.findById("register-otp")).thenReturn(Optional.empty());

        EmailTemplateService.Resolved resolved = service.get("register-otp");

        assertThat(resolved.overridden()).isFalse();
        assertThat(resolved.subject()).isEqualTo("Mã xác thực đăng ký NOVERA AI");
        assertThat(resolved.html()).contains("{{code}}").contains("{{b.title}}");
        assertThat(resolved.html().toLowerCase()).contains("<html");
    }

    @Test
    void overrideRowWinsOverCodeDefault() {
        EmailTemplate override = override("register-otp", "Mã của bạn là {{code}}",
                Map.of("title", "Mã OTP", "greeting", "Chào bạn"));
        when(repository.findAllByOrderByKeyAsc()).thenReturn(List.of(override));

        EmailTemplateService.Resolved resolved = service.listAll().stream()
                .filter(t -> t.key().equals("register-otp")).findFirst().orElseThrow();

        assertThat(resolved.overridden()).isTrue();
        assertThat(resolved.subject()).isEqualTo("Mã của bạn là {{code}}");
        assertThat(textOf(resolved, "title")).isEqualTo("Mã OTP");
        assertThat(textOf(resolved, "greeting")).isEqualTo("Chào bạn");
    }

    /** Đoạn văn admin chưa đụng tới vẫn phải lấy câu chữ mặc định trong code. */
    @Test
    void blocksMissingFromOverrideFallBackToCodeDefault() {
        EmailTemplate override = override("register-otp", "Tiêu đề mới", Map.of("body", "Đoạn mới"));
        when(repository.findById("register-otp")).thenReturn(Optional.of(override));

        EmailTemplateService.Resolved resolved = service.get("register-otp");

        assertThat(textOf(resolved, "body")).isEqualTo("Đoạn mới");
        assertThat(textOf(resolved, "title"))
                .isEqualTo(EmailTemplateKey.REGISTER_OTP.blocks().get(0).defaultText());
    }

    // ------------------------------------------------------------------ render

    @Test
    void renderFillsVariablesAndKeepsRawHtmlBlocks() {
        when(repository.findById("order-created")).thenReturn(Optional.empty());

        EmailTemplateService.RenderedEmail rendered = service.render(EmailTemplateKey.ORDER_CREATED,
                Map.of("recipientName", "Tuấn", "orderNumber", "ORD-001",
                        "items", "<tr><td>Sách</td></tr>"));

        assertThat(rendered.subject()).isEqualTo("Đặt hàng thành công - Mã đơn ORD-001");
        assertThat(rendered.html()).contains("<tr><td>Sách</td></tr>");
        assertThat(rendered.html()).contains("Tuấn");
        assertThat(rendered.text()).contains("Sách");
    }

    @Test
    void renderEscapesUserSuppliedValuesInHtml() {
        when(repository.findById("account-locked")).thenReturn(Optional.empty());

        EmailTemplateService.RenderedEmail rendered = service.render(EmailTemplateKey.ACCOUNT_LOCKED,
                Map.of("action", "<img src=x onerror=alert(1)>", "reason", "sai mật khẩu 3 lần"));

        assertThat(rendered.subject()).doesNotContain("<img");
        assertThat(rendered.html()).doesNotContain("<img");
        assertThat(rendered.html()).contains("&lt;img");
        assertThat(rendered.html()).contains("sai mật khẩu 3 lần");
    }

    @Test
    void renderInjectsBlockTextAndStillSupportsVariablesInsideIt() {
        when(repository.findById("verify-email")).thenReturn(Optional.of(
                override("verify-email", "Tiêu đề", Map.of("greeting", "Chào {{recipientName}}!"))));

        EmailTemplateService.RenderedEmail rendered = service.render(EmailTemplateKey.VERIFY_EMAIL,
                Map.of("recipientName", "Tuấn"));

        assertThat(rendered.html()).contains("Chào Tuấn!");
    }

    /** Câu chữ admin nhập là văn bản thuần nên phải bị escape, không phá vỡ thiết kế. */
    @Test
    void renderEscapesBlockTextTypedByAdmin() {
        when(repository.findById("verify-email")).thenReturn(Optional.of(
                override("verify-email", "Tiêu đề", Map.of("body", "<script>alert(1)</script>"))));

        String html = service.render(EmailTemplateKey.VERIFY_EMAIL, Map.of()).html();

        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("&lt;script&gt;");
    }

    // ------------------------------------------------------------------ lưu / khôi phục

    @Test
    void saveCreatesRowAndMarksTemplateAsOverridden() {
        when(repository.findById("verify-email")).thenReturn(Optional.empty());
        when(repository.save(any(EmailTemplate.class))).thenAnswer(call -> call.getArgument(0));
        UUID adminId = UUID.randomUUID();

        EmailTemplateService.Resolved resolved = service.update("verify-email", "Xác thực {{recipientName}}",
                withRequiredBlocks(Map.of()), adminId);

        assertThat(resolved.overridden()).isTrue();
        assertThat(resolved.subject()).isEqualTo("Xác thực {{recipientName}}");
        verify(repository).save(any(EmailTemplate.class));
    }

    @Test
    void saveRejectsUnknownVariableInsideBlockText() {
        assertThatThrownBy(() -> service.update("verify-email", "Tiêu đề",
                Map.of("body", "Chào {{khongHopLe}}"), UUID.randomUUID()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("khongHopLe");
        verify(repository, never()).save(any(EmailTemplate.class));
    }

    @Test
    void saveRejectsUnknownBlockKey() {
        assertThatThrownBy(() -> service.update("verify-email", "Tiêu đề",
                Map.of("khoangLa", "abc"), UUID.randomUUID()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("khoangLa");
    }

    /** Biến chứa HTML dựng sẵn chèn vào văn bản sẽ bị escape nên thành chữ vô nghĩa. */
    @Test
    void saveRejectsRawHtmlVariableInsideBlockText() {
        assertThatThrownBy(() -> service.update("order-created", "Tiêu đề",
                Map.of("body", "Sách: {{items}}"), UUID.randomUUID()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("items");
        verify(repository, never()).save(any(EmailTemplate.class));
    }

    @Test
    void saveRejectsBlankRequiredBlockButAllowsBlankOptionalBlock() {
        assertThatThrownBy(() -> service.update("verify-email", "Tiêu đề",
                withRequiredBlocks(Map.of("body", "   ")), UUID.randomUUID()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Đoạn thông báo");

        when(repository.findById("verify-email")).thenReturn(Optional.empty());
        when(repository.save(any(EmailTemplate.class))).thenAnswer(call -> call.getArgument(0));
        assertThat(service.update("verify-email", "Tiêu đề",
                withRequiredBlocks(Map.of("note", "")), UUID.randomUUID())
                .overridden()).isTrue();
    }

    @Test
    void saveRejectsBlankSubject() {
        assertThatThrownBy(() -> service.update("verify-email", "  ",
                Map.of("body", "Nội dung"), UUID.randomUUID()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Tiêu đề");
    }

    @Test
    void resetDeletesRowAndFallsBackToCodeDefault() {
        EmailTemplateService.Resolved resolved = service.reset("password-reset");

        verify(repository).deleteById("password-reset");
        assertThat(resolved.overridden()).isFalse();
        assertThat(resolved.html()).contains("{{resetUrl}}");
        assertThat(textOf(resolved, "title"))
                .isEqualTo(EmailTemplateKey.PASSWORD_RESET.blocks().get(0).defaultText());
    }

    @Test
    void unknownKeyIsRejected() {
        assertThatThrownBy(() -> service.get("khong-ton-tai"))
                .isInstanceOf(NotFoundException.class);
    }

    // ------------------------------------------------------------------ tính nhất quán dữ liệu mặc định

    @Test
    void sampleValuesCoverEveryVariableIncludingRawHtmlBlocks() {
        for (EmailTemplateKey key : EmailTemplateKey.values()) {
            Map<String, String> samples = service.sampleValues(key);
            assertThat(samples).containsKeys("siteUrl", "year");
            for (EmailTemplateVariable variable : key.variables()) {
                assertThat(samples).containsKey(variable.name());
                if (variable.rawHtml()) {
                    assertThat(samples.get(variable.name()).toLowerCase()).contains("<");
                }
            }
        }
    }

    /**
     * Thiết kế mặc định chỉ được dùng biến và đoạn văn đã khai báo — nếu không, admin bấm Lưu
     * nguyên bản gốc cũng bị chặn bởi validate.
     */
    @Test
    void everyDefaultDesignOnlyUsesDeclaredVariablesAndBlocks() {
        for (EmailTemplateKey key : EmailTemplateKey.values()) {
            when(repository.findById(key.key())).thenReturn(Optional.empty());
            EmailTemplateService.Resolved resolved = service.get(key.key());
            for (String name : renderer.placeholders(resolved.html())) {
                assertThat(key.hasVariable(name) || key.hasBlock(EmailTemplateRenderer.blockKeyOf(name)))
                        .as("thiết kế %s dùng placeholder chưa khai báo: %s", key.key(), name)
                        .isTrue();
            }
            for (String name : renderer.placeholders(resolved.subject())) {
                assertThat(key.hasVariable(name))
                        .as("tiêu đề %s dùng biến chưa khai báo: %s", key.key(), name)
                        .isTrue();
                assertThat(key.isRawHtml(name))
                        .as("tiêu đề %s không được chứa biến HTML: %s", key.key(), name)
                        .isFalse();
            }
        }
    }

    /** Mọi đoạn văn đều phải render được ngay từ câu chữ mặc định trong code. */
    @Test
    void everyDefaultBlockTextOnlyUsesDeclaredVariables() {
        for (EmailTemplateKey key : EmailTemplateKey.values()) {
            for (EmailTextBlock block : key.blocks()) {
                assertThat(block.defaultText())
                        .as("đoạn văn %s/%s chưa có câu chữ mặc định", key.key(), block.key())
                        .isNotBlank();
                for (String name : renderer.placeholders(block.defaultText())) {
                    assertThat(key.hasVariable(name))
                            .as("đoạn văn %s/%s dùng biến chưa khai báo: %s", key.key(), block.key(), name)
                            .isTrue();
                    assertThat(key.isRawHtml(name))
                            .as("đoạn văn %s/%s không được chứa biến HTML: %s", key.key(), block.key(), name)
                            .isFalse();
                }
            }
        }
    }

    /** Mỗi loại email phải có tiêu đề trong email, lời chào và đoạn thông báo chính. */
    @Test
    void everyTemplateHasTheThreeCoreBlocks() {
        Set<String> core = Set.of("title", "greeting", "body");
        for (EmailTemplateKey key : EmailTemplateKey.values()) {
            assertThat(key.blocks()).extracting(EmailTextBlock::key).as("thiếu đoạn văn ở %s", key.key())
                    .containsAll(core);
            assertThat(key.blocks()).filteredOn(b -> core.contains(b.key()))
                    .allMatch(EmailTextBlock::required);
        }
    }

    @Test
    void everyDefaultTemplateExistsOnClasspath() {
        for (EmailTemplateKey key : EmailTemplateKey.values()) {
            when(repository.findById(key.key())).thenReturn(Optional.empty());
            EmailTemplateService.Resolved resolved = service.get(key.key());
            assertThat(resolved.html())
                    .as("thiếu file thiết kế %s", key.resourcePath())
                    .isNotBlank()
                    .doesNotContain("templateUnavailable");
            assertThat(resolved.html().toLowerCase()).contains("<html");
        }
    }

    // ------------------------------------------------------------------ tiện ích

    private EmailTemplate override(String key, String subject, Map<String, String> blocks) {
        EmailTemplate template = new EmailTemplate();
        template.setKey(key);
        template.setSubject(subject);
        template.setBlocks(blocks);
        return template;
    }

    private String textOf(EmailTemplateService.Resolved resolved, String blockKey) {
        return resolved.blocks().stream()
                .filter(b -> b.key().equals(blockKey))
                .map(EmailTextBlock::defaultText)
                .findFirst().orElse(null);
    }

    /** Bản đầy đủ các đoạn bắt buộc của verify-email, rồi ghi đè bằng {@code overrides}. */
    private Map<String, String> withRequiredBlocks(Map<String, String> overrides) {
        Map<String, String> blocks = new LinkedHashMap<>();
        blocks.put("title", "Xác thực");
        blocks.put("greeting", "Chào bạn");
        blocks.put("body", "Bấm nút bên dưới");
        blocks.put("buttonLabel", "Xác thực");
        blocks.putAll(overrides);
        return blocks;
    }
}
