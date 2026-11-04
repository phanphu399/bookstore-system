package com.bookstore.notification;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit test logic render template: thay biến, escape, biến rawHtml, sinh plain-text
 * (docs/17 §2, §5).
 */
class EmailTemplateRendererTest {

    private final EmailTemplateRenderer renderer = new EmailTemplateRenderer();

    @Test
    void replacesSimpleAndCommonVariables() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("recipientName", "Tuấn");
        values.put("code", "482913");

        String html = renderer.render("<p>Xin chào {{recipientName}}, mã của bạn là <b>{{code}}</b></p>",
                values, Set.of());

        assertThat(html).isEqualTo("<p>Xin chào Tuấn, mã của bạn là <b>482913</b></p>");
    }

    @Test
    void replacesMissingValueWithEmptyStringSoPlaceholderNeverLeaks() {
        String html = renderer.render("<p>{{khongTonTai}}</p>", Map.of(), Set.of());

        assertThat(html).isEqualTo("<p></p>");
    }

    @Test
    void rendersNullValueAsEmptyString() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("recipientName", null);

        String html = renderer.render("<p>{{recipientName}}</p>", values, Set.of());

        assertThat(html).isEqualTo("<p></p>");
    }

    @Test
    void escapesValuesByDefault() {
        Map<String, String> values = Map.of("reason", "<script>alert(1)</script>");

        String html = renderer.render("<p>{{reason}}</p>", values, Set.of());

        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("&lt;script&gt;");
    }

    @Test
    void doesNotEscapeDeclaredRawHtmlVariables() {
        String block = "<tr><td>Sách</td></tr>";
        Map<String, String> values = Map.of("items", block);

        String html = renderer.render("<table>{{items}}</table>", values, Set.of("items"));

        assertThat(html).isEqualTo("<table>" + block + "</table>");
    }

    @Test
    void trimsWhitespaceInsidePlaceholder() {
        String html = renderer.render("<p>{{  code  }}</p>", Map.of("code", "123456"), Set.of());

        assertThat(html).isEqualTo("<p>123456</p>");
    }

    @Test
    void extractPlaceholdersIgnoresDuplicates() {
        Set<String> found = renderer.placeholders("{{a}} {{b}} {{a}}");

        assertThat(found).containsExactlyInAnyOrder("a", "b");
        assertThat(found).hasSize(2);
    }

    @Test
    void plainTextKeepsLinkHrefForClientsWithoutHtml() {
        String rendered = renderer.render(
                "<p>Chào bạn</p><a href=\"https://bookstore.test/verify?token=abc123\">Xác thực email</a>",
                Map.of(), Set.of());

        String text = renderer.toPlainText(rendered);

        assertThat(text).contains("Xác thực email");
        assertThat(text).contains("https://bookstore.test/verify?token=abc123");
    }

    @Test
    void plainTextCollapsesBlankLinesAndDecodesEntities() {
        String text = renderer.toPlainText("<p>Dòng 1 &amp; số 2</p><p></p><p>Dòng 3</p>");

        assertThat(text).contains("Dòng 1 & số 2");
        assertThat(text).contains("Dòng 3");
        assertThat(text).doesNotContain("&amp;");
        assertThat(text).doesNotContain("\n\n\n");
    }

    @Test
    void rawHtmlSampleBlocksDoNotLeakMarkupIntoPlainText() {
        Set<String> rawNames = new LinkedHashSet<>(Set.of("items"));
        String rendered = renderer.render("<table>{{items}}</table>",
                Map.of("items", "<tr><td>Clean Code</td><td>178.000 đ</td></tr>"), rawNames);

        String text = renderer.toPlainText(rendered);

        assertThat(text).contains("Clean Code");
        assertThat(text).contains("178.000 đ");
        assertThat(text).doesNotContain("<td>");
    }

    // ------------------------------------------------------------------ đoạn văn {{b.xxx}}

    @Test
    void rendersBlockPlaceholdersFromBlockValues() {
        String html = renderer.render("<h1>{{b.title}}</h1><p>{{b.body}}</p>",
                EmailTemplateRenderer.blockValues(Map.of("title", "Mã OTP", "body", "Dùng mã này")), Set.of());

        assertThat(html).isEqualTo("<h1>Mã OTP</h1><p>Dùng mã này</p>");
    }

    /** Câu chữ admin nhập là văn bản thuần nên luôn bị escape, kể cả khi chứa dấu nhấn mạnh. */
    @Test
    void escapesBlockTextLikeAnyOtherValue() {
        String html = renderer.render("<p>{{b.body}}</p>",
                EmailTemplateRenderer.blockValues(Map.of("body", "Giá <b>349.000 đ</b>")), Set.of());

        assertThat(html).isEqualTo("<p>Giá &lt;b&gt;349.000 đ&lt;/b&gt;</p>");
    }

    @Test
    void blockPlaceholdersSupportVariablesAndMissingValues() {
        String html = renderer.render("<p>{{b.greeting}}</p>",
                EmailTemplateRenderer.blockValues(Map.of("greeting", "Xin chào {{recipientName}}, {{khongCo}}!")), Set.of());

        assertThat(html).isEqualTo("<p>Xin chào , !</p>");
    }

    @Test
    void recognisesBlockPlaceholderNames() {
        assertThat(EmailTemplateRenderer.isBlockPlaceholder("b.title")).isTrue();
        assertThat(EmailTemplateRenderer.isBlockPlaceholder("title")).isFalse();
        assertThat(EmailTemplateRenderer.isBlockPlaceholder("b.")).isFalse();
        assertThat(EmailTemplateRenderer.blockKeyOf("b.greeting")).isEqualTo("greeting");
        assertThat(EmailTemplateRenderer.blockKeyOf("code")).isNull();
    }
}
