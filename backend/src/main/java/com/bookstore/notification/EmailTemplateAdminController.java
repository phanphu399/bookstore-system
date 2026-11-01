package com.bookstore.notification;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.security.CurrentUser;
import com.bookstore.notification.dto.EmailTemplateBlockResponse;
import com.bookstore.notification.dto.EmailTemplatePreviewResponse;
import com.bookstore.notification.dto.EmailTemplateResponse;
import com.bookstore.notification.dto.PreviewEmailTemplateRequest;
import com.bookstore.notification.dto.SendTestEmailTemplateRequest;
import com.bookstore.notification.dto.UpdateEmailTemplateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Quản lý câu chữ các đoạn văn trong email (docs/17): xem, sửa, khôi phục mặc định,
 * xem thử và gửi thử. Yêu cầu quyền {@code notification:manage} (khai trong SecurityConfig).
 *
 * <p>Thiết kế HTML của email nằm trong code và không sửa được ở đây — API chỉ nhận câu chữ.
 */
@RestController
@RequestMapping("/api/admin/email-templates")
@Tag(name = "Email templates", description = "Quản lý câu chữ email (notification:manage)")
public class EmailTemplateAdminController {

    private final EmailTemplateService templateService;
    private final EmailService emailService;

    public EmailTemplateAdminController(EmailTemplateService templateService, EmailService emailService) {
        this.templateService = templateService;
        this.emailService = emailService;
    }

    @GetMapping
    @Operation(summary = "Danh sách câu chữ các đoạn văn trong từng loại email")
    public List<EmailTemplateResponse> list() {
        return templateService.listAll().stream().map(this::toResponse).toList();
    }

    @GetMapping("/{key}")
    @Operation(summary = "Chi tiết câu chữ của một loại email")
    public EmailTemplateResponse get(@PathVariable String key) {
        return toResponse(templateService.get(key));
    }

    @PutMapping("/{key}")
    @Operation(summary = "Lưu câu chữ admin sửa (ghi đè bản mặc định trong code)")
    public EmailTemplateResponse update(@PathVariable String key,
                                        @Valid @RequestBody UpdateEmailTemplateRequest request) {
        return toResponse(templateService.update(key, request.subject(), request.blocks(), CurrentUser.id()));
    }

    @DeleteMapping("/{key}")
    @Operation(summary = "Khôi phục câu chữ về bản mặc định trong code")
    public ResponseEntity<Void> reset(@PathVariable String key) {
        templateService.reset(key);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{key}/preview")
    @Operation(summary = "Xem thử email với câu chữ và dữ liệu tuỳ chỉnh (không gửi email)")
    public EmailTemplatePreviewResponse preview(@PathVariable String key,
                                                @RequestBody(required = false)
                                                @Valid PreviewEmailTemplateRequest request) {
        EmailTemplateService.Resolved draft = draftOf(key, request == null ? null : request.subject(),
                request == null ? null : request.blocks());
        EmailTemplateService.RenderedEmail rendered = templateService.render(
                draft, previewValues(key, request == null ? null : request.variables()));
        return new EmailTemplatePreviewResponse(rendered.subject(), rendered.html(), rendered.text());
    }

    @PostMapping("/{key}/send-test")
    @Operation(summary = "Gửi thử email tới email của quản trị viên đang đăng nhập")
    public ResponseEntity<Void> sendTest(@PathVariable String key,
                                         @Valid @RequestBody SendTestEmailTemplateRequest request) {
        String to = request.to() == null || request.to().isBlank() ? CurrentUser.email() : request.to();
        EmailTemplateService.Resolved draft = draftOf(key, request.subject(), request.blocks());
        EmailTemplateService.RenderedEmail rendered = templateService.render(
                draft, previewValues(key, request.variables()));
        if (!emailService.sendTestEmail(to, rendered.subject(), rendered.html(), rendered.text())) {
            throw new BadRequestException("Không gửi được email thử tới " + to
                    + ". Kiểm tra cấu hình kênh gửi email (xem /actuator/health → mailTransport).");
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).build();
    }

    // ------------------------------------------------------------------ nội bộ

    /**
     * Bản dùng để xem thử/gửi thử: câu chữ admin đang soạn, thiếu thì lấy bản đang lưu.
     * Không validate ở đây — admin cần xem thử được cả khi đang sửa dở;
     * chỉ khi bấm Lưu mới chặn đoạn văn lạ, đoạn bắt buộc bị xoá hay biến không hợp lệ.
     */
    private EmailTemplateService.Resolved draftOf(String key, String subject, Map<String, String> draftBlocks) {
        EmailTemplateService.Resolved saved = templateService.get(key);
        Map<String, String> texts = new LinkedHashMap<>(templateService.blockTexts(saved));
        if (draftBlocks != null) {
            draftBlocks.forEach((blockKey, text) -> {
                if (text != null) {
                    texts.put(blockKey, text);
                }
            });
        }
        List<EmailTextBlock> blocks = saved.blocks().stream()
                .map(block -> new EmailTextBlock(block.key(), block.label(),
                        texts.getOrDefault(block.key(), ""), block.required()))
                .toList();
        return new EmailTemplateService.Resolved(saved.key(),
                subject == null || subject.isBlank() ? saved.subject() : subject,
                saved.html(), blocks, saved.overridden(), saved.updatedAt());
    }

    /** Giá trị mẫu của template, ghi đè bằng dữ liệu admin nhập ở khung "dữ liệu xem thử". */
    private Map<String, String> previewValues(String key, Map<String, String> overrides) {
        return templateService.withCommonValues(
                merge(templateService.sampleValues(EmailTemplateKey.fromKey(key)), overrides));
    }

    private Map<String, String> merge(Map<String, String> base, Map<String, String> overrides) {
        Map<String, String> merged = new LinkedHashMap<>(base);
        if (overrides != null) {
            overrides.forEach((k, v) -> {
                if (v != null) {
                    merged.put(k, v);
                }
            });
        }
        return merged;
    }

    private EmailTemplateResponse toResponse(EmailTemplateService.Resolved resolved) {
        EmailTemplateKey key = EmailTemplateKey.fromKey(resolved.key());
        return new EmailTemplateResponse(
                resolved.key(),
                key == null ? resolved.key() : key.displayName(),
                key == null ? "" : key.description(),
                resolved.subject(),
                resolved.overridden() ? EmailTemplateResponse.SOURCE_OVERRIDE
                        : EmailTemplateResponse.SOURCE_DEFAULT,
                key == null ? List.of() : toBlockResponses(key, resolved),
                key == null ? List.of() : key.variables(),
                resolved.updatedAt());
    }

    private List<EmailTemplateBlockResponse> toBlockResponses(EmailTemplateKey key,
                                                              EmailTemplateService.Resolved resolved) {
        return resolved.blocks().stream()
                .map(block -> {
                    String defaultText = key.blocks().stream()
                            .filter(d -> d.key().equals(block.key()))
                            .map(EmailTextBlock::defaultText)
                            .findFirst().orElse("");
                    String text = block.defaultText() == null ? "" : block.defaultText();
                    return new EmailTemplateBlockResponse(block.key(), block.label(), text, defaultText,
                            block.required(), !text.equals(defaultText));
                })
                .toList();
    }
}
