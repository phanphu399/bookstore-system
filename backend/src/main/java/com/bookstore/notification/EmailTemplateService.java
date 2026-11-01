package com.bookstore.notification;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Nguồn nội dung email: thiết kế HTML trong code ({@code templates/email/*.html}) và
 * câu chữ do admin sửa trên web (bảng {@code email_templates}).
 *
 * <p>Mỗi loại email có hai phần: <b>thiết kế</b> (khung/màu/bảng, không ai sửa từ web) và
 * <b>các đoạn văn</b> — khai báo ở {@link EmailTemplateKey#blocks()}, đặt vào thiết kế qua
 * {@code {{b.<key>}}}. Quy tắc ưu tiên cho từng đoạn văn: admin đã lưu thì dùng bản đó,
 * chưa lưu thì dùng câu chữ mặc định trong code.
 *
 * <p>Đoạn văn được escape khi render nên admin nhập văn bản tuỳ ý mà không phá vỡ HTML;
 * vì vậy các biến chứa HTML dựng sẵn (vd {@code items}) không được dùng trong đoạn văn.
 */
@Service
public class EmailTemplateService {

    private static final Logger log = LoggerFactory.getLogger(EmailTemplateService.class);

    private final EmailTemplateRepository repository;
    private final EmailTemplateRenderer renderer;
    private final AppProperties appProperties;

    public EmailTemplateService(EmailTemplateRepository repository,
                                EmailTemplateRenderer renderer,
                                AppProperties appProperties) {
        this.repository = repository;
        this.renderer = renderer;
        this.appProperties = appProperties;
    }

    /**
     * Template đã quyết định nguồn dùng để render.
     *
     * @param html       thiết kế (luôn lấy từ file trong code)
     * @param blocks     câu chữ cuối cùng cho từng đoạn văn, theo đúng thứ tự khai báo
     */
    public record Resolved(String key, String subject, String html, List<EmailTextBlock> blocks,
                            boolean overridden, Instant updatedAt) {
    }

    /** Email đã render sẵn (HTML + plain-text). */
    public record RenderedEmail(String subject, String html, String text) {
    }

    // ------------------------------------------------------------------ đọc

    /** Danh sách template: đoạn văn mặc định trong code, bản ghi đè từ DB được hợp nhất vào. */
    @Transactional(readOnly = true)
    public List<Resolved> listAll() {
        Map<String, EmailTemplate> overrides = new LinkedHashMap<>();
        repository.findAllByOrderByKeyAsc().forEach(t -> overrides.put(t.getKey(), t));
        List<Resolved> result = new ArrayList<>();
        for (EmailTemplateKey key : EmailTemplateKey.values()) {
            result.add(resolve(key, overrides.get(key.key())));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Resolved get(String key) {
        EmailTemplateKey templateKey = requireKey(key);
        return resolve(templateKey, repository.findById(templateKey.key()).orElse(null));
    }

    /** Nội dung dùng để gửi mail thật (ưu tiên bản ghi đè trong DB). */
    @Transactional(readOnly = true)
    public Resolved resolveForSending(EmailTemplateKey key) {
        return resolve(key, repository.findById(key.key()).orElse(null));
    }

    private Resolved resolve(EmailTemplateKey key, EmailTemplate override) {
        Map<String, String> saved = override == null ? Map.of() : override.getBlocks();
        List<EmailTextBlock> blocks = new ArrayList<>(key.blocks().size());
        for (EmailTextBlock block : key.blocks()) {
            String text = saved.get(block.key());
            blocks.add(new EmailTextBlock(block.key(), block.label(),
                    text != null ? text : block.defaultText(), block.required()));
        }
        String subject = override == null ? defaultSubject(key) : override.getSubject();
        return new Resolved(key.key(), subject, loadDefaultHtml(key), List.copyOf(blocks),
                override != null, override == null ? null : override.getUpdatedAt());
    }

    // ------------------------------------------------------------------ render

    /**
     * Render template với dữ liệu thật. Biến không được cung cấp sẽ thành chuỗi rỗng
     * (không để lộ {@code {{...}}} trong email gửi đi).
     */
    @Transactional(readOnly = true)
    public RenderedEmail render(EmailTemplateKey key, Map<String, String> values) {
        return render(resolveForSending(key), values);
    }

    @Transactional(readOnly = true)
    public RenderedEmail render(Resolved template, Map<String, String> values) {
        EmailTemplateKey key = EmailTemplateKey.fromKey(template.key());
        Set<String> rawNames = new LinkedHashSet<>();
        if (key != null) {
            key.variables().stream().filter(EmailTemplateVariable::rawHtml)
                    .map(EmailTemplateVariable::name).forEach(rawNames::add);
        }
        Map<String, String> all = new LinkedHashMap<>(values == null ? Map.of() : values);
        // Đoạn văn chèn như biến thường nên bị escape; link kiểu {{verifyUrl}} trong câu chữ
        // vẫn ra đúng vì nó nằm trong thuộc tính href của thiết kế, không phải trong đoạn văn.
        all.putAll(EmailTemplateRenderer.blockValues(blockTexts(template)));
        String html = renderer.render(template.html(), all, rawNames);
        String text = renderer.toPlainText(html);
        return new RenderedEmail(renderer.render(template.subject(), all, Set.of()).trim(), html, text);
    }

    // ------------------------------------------------------------------ ghi (admin)

    @Transactional
    public Resolved update(String key, String subject, Map<String, String> blocks, UUID actorId) {
        EmailTemplateKey templateKey = requireKey(key);
        if (subject == null || subject.isBlank()) {
            throw new BadRequestException("Tiêu đề email không được để trống.");
        }
        validate(templateKey, subject, blocks);

        EmailTemplate template = repository.findById(templateKey.key()).orElseGet(EmailTemplate::new);
        template.setKey(templateKey.key());
        template.setSubject(subject.trim());
        template.setBlocks(blocks);
        template.setUpdatedBy(actorId);
        repository.save(template);
        log.info("Admin {} cập nhật đoạn văn của template email '{}'", actorId, templateKey.key());
        return resolve(templateKey, template);
    }

    /** Xoá bản ghi đè → câu chữ quay về mặc định trong code. */
    @Transactional
    public Resolved reset(String key) {
        EmailTemplateKey templateKey = requireKey(key);
        repository.deleteById(templateKey.key());
        log.info("Khôi phục đoạn văn template email '{}' về mặc định", templateKey.key());
        return resolve(templateKey, null);
    }

    // ------------------------------------------------------------------ tiện ích

    /** Giá trị mẫu cho từng biến — dùng xem thử và gửi thử. */
    public Map<String, String> sampleValues(EmailTemplateKey key) {
        Map<String, String> values = new LinkedHashMap<>();
        for (EmailTemplateVariable variable : key.variables()) {
            values.put(variable.name(), variable.rawHtml() ? sampleHtmlBlock(variable.name(), variable.example())
                    : variable.example());
        }
        return withCommonValues(values);
    }

    /** Câu chữ cuối cùng của từng đoạn văn, theo thứ tự khai báo. */
    public Map<String, String> blockTexts(Resolved template) {
        Map<String, String> texts = new LinkedHashMap<>();
        for (EmailTextBlock block : template.blocks()) {
            texts.put(block.key(), block.defaultText() == null ? "" : block.defaultText());
        }
        return texts;
    }

    /**
     * Biến rawHtml (items/note/reason) cần mẫu là khối HTML để preview giống hệt email thật.
     * Khối mẫu chỉ dùng cho xem thử, không đi qua escapeHtml.
     */
    private String sampleHtmlBlock(String name, String example) {
        return switch (name) {
            case "items" -> "<tr>"
                    + "<td style=\"padding:12px 14px;border-bottom:1px solid #e2e8f0;font-size:13.5px;color:#0f172a;line-height:1.4;\">"
                    + escapeHtml(example)
                    + "<span style=\"display:block;margin-top:2px;font-size:12px;color:#64748b;\">"
                    + "89.000 đ × 2</span></td>"
                    + "<td align=\"right\" valign=\"top\" style=\"padding:12px 14px;border-bottom:1px solid #e2e8f0;"
                    + "font-size:13.5px;font-weight:700;color:#0f172a;white-space:nowrap;\">178.000 đ</td></tr>";
            case "note" -> "<p style=\"margin:10px 0 0 0;padding-top:10px;border-top:1px dashed #e2e8f0;"
                    + "font-size:13px;color:#475569;\"><strong style=\"color:#0f172a;\">Ghi chú:</strong> "
                    + escapeHtml(example) + "</p>";
            case "reason" -> "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\""
                    + " style=\"background:#fef2f2;border:1px solid #fecaca;border-radius:12px;margin:16px 0;\">"
                    + "<tr><td style=\"padding:12px 16px;font-size:13.5px;line-height:1.6;color:#991b1b;\">"
                    + "<strong>Lý do:</strong> " + escapeHtml(example) + "</td></tr></table>";
            case "paymentBlock" -> "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background:#f0fdf4;border:1.5px solid #86efac;border-radius:14px;margin:18px 0;overflow:hidden;\">"
                    + "<tr><td style=\"padding:18px 18px 20px 18px;\">"
                    + "<div align=\"center\" style=\"text-align:center;margin-bottom:12px;\">"
                    + "<span style=\"display:inline-block;padding:4px 12px;background:#dcfce7;color:#15803d;font-size:11px;font-weight:700;border-radius:9999px;text-transform:uppercase;letter-spacing:0.5px;\">"
                    + "Quét mã VietQR thanh toán</span>"
                    + "<h3 style=\"margin:8px 0 4px 0;font-size:16px;font-weight:800;color:#0f172a;\">Thông tin chuyển khoản Sacombank</h3>"
                    + "<p style=\"margin:0;font-size:13px;line-height:1.5;color:#475569;\">"
                    + "Mở ứng dụng ngân hàng bất kỳ để quét mã QR hoặc chuyển khoản chính xác:</p>"
                    + "</div>"
                    + "<div align=\"center\" style=\"text-align:center;margin:14px 0;\">"
                    + "<div style=\"background:#ffffff;padding:10px;border-radius:14px;border:1px solid #bbf7d0;display:inline-block;box-shadow:0 3px 10px rgba(0,0,0,0.06);\">"
                    + "<img src=\"https://img.vietqr.io/image/970403-070136262120-compact2.png?amount=349000&addInfo=DHBS202609270001&accountName=PHAN%20MY%20PHU\" alt=\"Mã VietQR Sacombank\" width=\"160\" height=\"160\" style=\"display:block;border-radius:8px;width:160px;height:160px;max-width:100%;object-fit:contain;\">"
                    + "</div>"
                    + "<p style=\"margin:6px 0 0 0;font-size:11.5px;font-weight:700;color:#16a34a;\">⚡ Quét mã để tự động điền STK & số tiền</p>"
                    + "</div>"
                    + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background:#ffffff;border:1px solid #dcfce7;border-radius:10px;font-size:13px;margin-top:12px;overflow:hidden;\">"
                    + "<tr><td style=\"padding:9px 12px;color:#64748b;border-bottom:1px solid #f1f5f9;width:38%;\">Ngân hàng</td>"
                    + "<td align=\"right\" style=\"padding:9px 12px;font-weight:700;color:#0f172a;border-bottom:1px solid #f1f5f9;\">Sacombank (STB - 970403)</td></tr>"
                    + "<tr><td style=\"padding:9px 12px;color:#64748b;border-bottom:1px solid #f1f5f9;\">Số tài khoản</td>"
                    + "<td align=\"right\" style=\"padding:9px 12px;font-weight:800;font-size:14.5px;color:#059669;letter-spacing:0.5px;border-bottom:1px solid #f1f5f9;font-family:Consolas,monospace;\">070136262120</td></tr>"
                    + "<tr><td style=\"padding:9px 12px;color:#64748b;border-bottom:1px solid #f1f5f9;\">Chủ tài khoản</td>"
                    + "<td align=\"right\" style=\"padding:9px 12px;font-weight:700;color:#0f172a;border-bottom:1px solid #f1f5f9;\">PHAN MY PHU</td></tr>"
                    + "<tr><td style=\"padding:9px 12px;color:#64748b;border-bottom:1px solid #f1f5f9;\">Số tiền</td>"
                    + "<td align=\"right\" style=\"padding:9px 12px;font-weight:800;font-size:14.5px;color:#059669;border-bottom:1px solid #f1f5f9;\">349.000 đ</td></tr>"
                    + "<tr><td style=\"padding:9px 12px;color:#64748b;\">Nội dung CK</td>"
                    + "<td align=\"right\" style=\"padding:9px 12px;\"><span style=\"font-weight:800;color:#4338ca;background:#e0e7ff;padding:3px 8px;border-radius:6px;font-family:Consolas,monospace;font-size:13px;display:inline-block;\">DHBS202609270001</span></td></tr>"
                    + "</table>"
                    + "<p style=\"margin:10px 0 0 0;font-size:12px;color:#64748b;text-align:center;line-height:1.4;\">Hệ thống sẽ tự động xác nhận đơn hàng ngay sau khi nhận được thông báo chuyển khoản.</p>"
                    + "</td></tr></table>";
            default -> example;
        };
    }

    private String escapeHtml(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** Bổ sung biến dùng chung (siteUrl, year) vào dữ liệu mà caller chuẩn bị. */
    public Map<String, String> withCommonValues(Map<String, String> values) {
        Map<String, String> merged = new LinkedHashMap<>(values == null ? Map.of() : values);
        merged.putIfAbsent("siteUrl", appProperties.mail().siteUrl());
        merged.putIfAbsent("year", String.valueOf(Year.now().getValue()));
        return merged;
    }

    // ------------------------------------------------------------------ kiểm tra dữ liệu admin nhập

    /**
     * Chặn nội dung sẽ làm hỏng email: đoạn văn lạ, đoạn bắt buộc bị xoá,
     * biến không tồn tại, hoặc nhét biến chứa HTML dựng sẵn vào đoạn văn.
     */
    private void validate(EmailTemplateKey key, String subject, Map<String, String> blocks) {
        Map<String, String> submitted = blocks == null ? Map.of() : blocks;
        submitted.forEach((blockKey, text) -> {
            if (!key.hasBlock(blockKey)) {
                throw new BadRequestException("Template không có đoạn văn '" + blockKey
                        + "'. Đoạn văn hợp lệ: " + String.join(", ", blockKeys(key)));
            }
            if (text != null && text.length() > 4000) {
                throw new BadRequestException("Đoạn văn '" + labelOf(key, blockKey) + "' quá dài (tối đa 4000 ký tự).");
            }
            validateVariables(key, labelOf(key, blockKey), text);
        });
        for (EmailTextBlock block : key.blocks()) {
            if (block.required() && (submitted.get(block.key()) == null || submitted.get(block.key()).isBlank())) {
                throw new BadRequestException("Đoạn văn '" + block.label() + "' không được để trống.");
            }
        }
        validateVariables(key, "Tiêu đề email", subject);
    }

    /** Chỉ cho dùng biến thật của template; biến HTML dựng sẵn không dùng trong văn bản. */
    private void validateVariables(EmailTemplateKey key, String where, String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        Set<String> unknown = new LinkedHashSet<>();
        Set<String> rawUsed = new LinkedHashSet<>();
        for (String name : renderer.placeholders(text)) {
            String blockKey = EmailTemplateRenderer.blockKeyOf(name);
            if (blockKey != null) {
                if (!key.hasBlock(blockKey)) {
                    unknown.add(name);
                }
                continue;
            }
            if (!key.hasVariable(name)) {
                unknown.add(name);
            } else if (key.isRawHtml(name)) {
                rawUsed.add(name);
            }
        }
        if (!unknown.isEmpty()) {
            throw new BadRequestException(where + " chứa biến không hợp lệ: " + String.join(", ", unknown)
                    + ". Biến hợp lệ: " + String.join(", ", variableNames(key)));
        }
        if (!rawUsed.isEmpty()) {
            throw new BadRequestException(where + " không được dùng biến chứa mã HTML: "
                    + String.join(", ", rawUsed) + ". Hãy viết thành chữ thường.");
        }
    }

    private String labelOf(EmailTemplateKey key, String blockKey) {
        return key.blocks().stream().filter(b -> b.key().equals(blockKey))
                .map(EmailTextBlock::label).findFirst().orElse(blockKey);
    }

    private List<String> blockKeys(EmailTemplateKey key) {
        return key.blocks().stream().map(EmailTextBlock::key).toList();
    }

    private List<String> variableNames(EmailTemplateKey key) {
        return key.variables().stream().map(EmailTemplateVariable::name).toList();
    }

    private EmailTemplateKey requireKey(String key) {
        EmailTemplateKey value = key == null ? null : EmailTemplateKey.fromKey(key);
        if (value == null) {
            throw new NotFoundException("Không tìm thấy template email '" + key + "'.");
        }
        return value;
    }

    private String defaultSubject(EmailTemplateKey key) {
        return switch (key) {
            case VERIFY_EMAIL -> "Xác thực email tài khoản NOVERA AI";
            case REGISTER_OTP -> "Mã xác thực đăng ký NOVERA AI";
            case PASSWORD_RESET -> "Khôi phục mật khẩu NOVERA AI";
            case ORDER_CREATED -> "Đặt hàng thành công - Mã đơn {{orderNumber}}";
            case ORDER_STATUS_CHANGED -> "Cập nhật trạng thái đơn {{orderNumber}}";
            case ORDER_CANCELLED -> "Đơn hàng {{orderNumber}} đã huỷ";
            case ACCOUNT_LOCKED -> "Tài khoản của bạn đã bị {{action}}";
        };
    }

    private String loadDefaultHtml(EmailTemplateKey key) {
        ClassPathResource resource = new ClassPathResource(key.resourcePath());
        if (!resource.exists()) {
            log.error("Thiếu file thiết kế email: {}", key.resourcePath());
            return "<p>{{templateUnavailable}}</p>";
        }
        try (var in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Không đọc được thiết kế email " + key.resourcePath(), ex);
        }
    }
}
