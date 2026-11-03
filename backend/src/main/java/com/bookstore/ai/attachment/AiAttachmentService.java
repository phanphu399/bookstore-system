package com.bookstore.ai.attachment;

import com.bookstore.ai.llm.LlmException;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.llm.LlmRequest;
import com.bookstore.ai.llm.LlmResult;
import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.document.extraction.ExtractedText;
import com.bookstore.document.extraction.PdfTextExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Phân tích file/ảnh đính kèm của người dùng trước khi đưa vào AI advisor (docs/08):
 * ảnh → vision LLM đọc nội dung (OCR + mô tả); PDF → trích văn bản; TXT/MD → đọc trực tiếp.
 *
 * <p>Đảm bảo an toàn: giới hạn loại file, kích thước, độ dài nội dung; mọi lỗi LLM/không
 * hỗ trợ đều có fallback deterministic (content rỗng kèm {@code note}) — không chặn chat.
 */
@Service
public class AiAttachmentService {

    private static final Logger log = LoggerFactory.getLogger(AiAttachmentService.class);

    private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
    private static final long MAX_PDF_BYTES = 10L * 1024 * 1024;
    private static final long MAX_TEXT_BYTES = 2L * 1024 * 1024;
    private static final int MAX_CONTENT_CHARS = 12_000;

    private final LlmProvider llmProvider;
    private final PdfTextExtractor pdfTextExtractor;

    public AiAttachmentService(LlmProvider llmProvider, PdfTextExtractor pdfTextExtractor) {
        this.llmProvider = llmProvider;
        this.pdfTextExtractor = pdfTextExtractor;
    }

    public AttachmentAnalysis analyze(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File đính kèm không được để trống.");
        }
        String name = file.getOriginalFilename() == null ? "attachment" : file.getOriginalFilename();
        String mimeType = resolveMimeType(file);
        String kind = kindOf(mimeType);

        try {
            byte[] bytes = file.getBytes();
            if (bytes.length == 0) {
                throw new BadRequestException("File đính kèm rỗng.");
            }
            return switch (kind) {
                case "IMAGE" -> analyzeImage(name, mimeType, bytes);
                case "PDF" -> analyzePdf(name, mimeType, bytes);
                default -> analyzeText(name, mimeType, bytes);
            };
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Attachment phân tích lỗi: {} ({})", name, ex.getMessage());
            throw new BadRequestException("Không đọc được nội dung file đính kèm: " + ex.getMessage());
        }
    }

    // ------------------------------------------------------ kinds

    private static String kindOf(String mimeType) {
        if (mimeType.startsWith("image/")) {
            return "IMAGE";
        }
        if ("application/pdf".equals(mimeType)) {
            return "PDF";
        }
        if (mimeType.startsWith("text/") || "application/markdown".equals(mimeType)) {
            return "TEXT";
        }
        throw new BadRequestException("Loại file không được hỗ trợ: " + mimeType
                + ". Chỉ chấp nhận ảnh (PNG/JPG/WEBP/GIF), PDF, TXT hoặc MD.");
    }

    /** Xác định MIME: ưu tiên content-type của request; nếu không rõ thì đoán theo đuôi file. */
    private static String resolveMimeType(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank()
                && !"application/octet-stream".equalsIgnoreCase(contentType)) {
            return contentType.toLowerCase(Locale.ROOT);
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".gif")) return "image/gif";
        if (name.endsWith(".bmp")) return "image/bmp";
        if (name.endsWith(".pdf")) return "application/pdf";
        if (name.endsWith(".md") || name.endsWith(".markdown")) return "text/markdown";
        if (name.endsWith(".txt")) return "text/plain";
        throw new BadRequestException("Không xác định được loại file. Chỉ chấp nhận ảnh (PNG/JPG/WEBP/GIF), PDF, TXT hoặc MD.");
    }

    // ------------------------------------------------------ analyzers

    private AttachmentAnalysis analyzeImage(String name, String mimeType, byte[] bytes) {
        checkSize(name, bytes.length, MAX_IMAGE_BYTES);
        try {
            LlmResultView view = readImageWithVision(bytes, mimeType);
            if (isBlank(view.content)) {
                return new AttachmentAnalysis(name, mimeType, "IMAGE", "", true, null, null,
                        "Không đọc được nội dung ảnh (vision không trả kết quả).");
            }
            return new AttachmentAnalysis(name, mimeType, "IMAGE", truncate(view.content), false,
                    view.provider, view.model, null);
        } catch (LlmException ex) {
            // Model/gateway đang chạy không hỗ trợ ảnh (vd: OPENAI_BASE_URL trỏ gateway chat-text
            // hoặc AI_LLM_MODEL không phải model vision) → fallback rõ lý do để gỡ lỗi nhanh.
            log.warn("Attachment: vision lỗi {}, fallback: {}", name, ex.getMessage());
            String providerModel = llmProvider.provider() + "/" + llmProvider.model();
            return new AttachmentAnalysis(name, mimeType, "IMAGE", "", true,
                    llmProvider.provider(), llmProvider.model(),
                    "Model " + providerModel + " không hỗ trợ phân tích ảnh (vision). "
                    + "Trên Render hãy đặt AI_LLM_MODEL=gpt-4o-mini hoặc model vision của OpenAI "
                    + "và BỎ OPENAI_BASE_URL nếu nó trỏ gateway chỉ xử lý text.");
        }
    }

    private LlmResultView readImageWithVision(byte[] bytes, String mimeType) throws LlmException {
        LlmRequest request = new LlmRequest(
                AiPromptTemplates.imageAnalysisSystem(),
                AiPromptTemplates.imageAnalysisUser(),
                false,
                List.of(new LlmRequest.LlmImage(bytes, mimeType)));
        LlmResult result = llmProvider.complete(request);
        if (result == null || result.content() == null) {
            throw new LlmException("Vision trả kết quả rỗng.");
        }
        return new LlmResultView(result.content(),
                llmProvider.provider(), llmProvider.model());
    }

    private AttachmentAnalysis analyzePdf(String name, String mimeType, byte[] bytes) {
        checkSize(name, bytes.length, MAX_PDF_BYTES);
        ExtractedText extracted = pdfTextExtractor.extract(bytes);
        if (!extracted.hasText()) {
            throw new BadRequestException("PDF không có lớp chữ (bản scan ảnh). Vui lòng dùng PDF có văn bản."
                    + constPlural(extracted.pageCount()));
        }
        StringBuilder sb = new StringBuilder();
        List<String> pages = extracted.pages();
        for (int i = 0; i < pages.size(); i++) {
            String page = pages.get(i);
            if (page == null || page.isBlank()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append("\n\n");
            }
            sb.append(page.strip());
        }
        String content = sb.toString().trim();
        if (content.isEmpty()) {
            throw new BadRequestException("PDF không có nội dung chữ trích xuất được.");
        }
        return new AttachmentAnalysis(name, mimeType, "PDF", truncate(content), false,
                null, null, null);
    }

    private AttachmentAnalysis analyzeText(String name, String mimeType, byte[] bytes) {
        checkSize(name, bytes.length, MAX_TEXT_BYTES);
        String content = new String(bytes, StandardCharsets.UTF_8);
        if (content.isBlank()) {
            throw new BadRequestException("File văn bản không có nội dung.");
        }
        return new AttachmentAnalysis(name, mimeType, "TEXT", truncate(content.strip()), false,
                null, null, null);
    }

    // ------------------------------------------------------ helpers

    private static void checkSize(String name, long size, long max) {
        if (size > max) {
            throw new BadRequestException("File " + name + " quá lớn (tối đa " + (max / (1024 * 1024)) + "MB).");
        }
    }

    private static String constPlural(int pageCount) {
        return pageCount > 1 ? " (PDF có " + pageCount + " trang)." : ".";
    }

    private static String truncate(String content) {
        if (content == null || content.length() <= MAX_CONTENT_CHARS) {
            return content == null ? "" : content;
        }
        return content.substring(0, MAX_CONTENT_CHARS) + "\n… (đã cắt bớt do nội dung quá dài)";
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private record LlmResultView(String content, String provider, String model) {
    }
}