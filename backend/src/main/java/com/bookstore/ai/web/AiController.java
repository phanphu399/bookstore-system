package com.bookstore.ai.web;

import com.bookstore.ai.advisor.AiAdvisorRequest;
import com.bookstore.ai.advisor.AiAdvisorResponse;
import com.bookstore.ai.advisor.AiAdvisorService;
import com.bookstore.ai.attachment.AiAttachmentService;
import com.bookstore.ai.attachment.AttachmentAnalysis;
import com.bookstore.ai.conversation.AiConversationService;
import com.bookstore.ai.rag.RagAnswerResponse;
import com.bookstore.ai.rag.RagAnswerService;
import com.bookstore.ai.rag.RagQueryRequest;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * AI Book Advisor (docs/07 §7, docs/08). Advisor (search/stream/advisor) cho phép khách
 * vãng lai dùng qua bong bóng chat (rate limit vẫn áp dụng — bucket riêng cho khách);
 * các endpoint hội thoại/feedback/RAG/đính kèm vẫn bắt buộc đăng nhập + {@code ai:use}.
 * LLM chỉ rank/giải thích trong candidates thật; backend kiểm chứng và hydrate từ PostgreSQL.
 */
@RestController
@RequestMapping("/api/ai")
@Tag(name = "AI Advisor", description = "Tư vấn sách có kiểm chứng (grounded)")
public class AiController {

    private static final Logger log = LoggerFactory.getLogger(AiController.class);

    private static final ExecutorService SSE_EXECUTOR = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "ai-sse");
        thread.setDaemon(true);
        return thread;
    });

    private final AiAdvisorService advisorService;
    private final AiConversationService conversationService;
    private final RagAnswerService ragAnswerService;
    private final AiAttachmentService attachmentService;

    public AiController(AiAdvisorService advisorService,
                        AiConversationService conversationService,
                        RagAnswerService ragAnswerService,
                        AiAttachmentService attachmentService) {
        this.advisorService = advisorService;
        this.conversationService = conversationService;
        this.ragAnswerService = ragAnswerService;
        this.attachmentService = attachmentService;
    }

    @Operation(summary = "AI Book Advisor: trích tiêu chí → retrieval → xếp hạng có kiểm chứng")
    @PostMapping("/search")
    public AiAdvisorResponse search(@Valid @RequestBody AiAdvisorRequest request) {
        return advisorService.advise(CurrentUser.idOrNull(), request);
    }

    /**
     * Streaming SSE (text/event-stream): gửi sự kiện {@code conn} → loạt {@code stage}
     * (criteria/retrieval/ranking) → nhiều {@code token} (chữ hiện dần) → {@code done}
     * kèm toàn bộ {@link AiAdvisorResponse}, hoặc {@code error} khi pipeline thất bại.
     * Giữ nguyên toàn bộ đảm bảo của phiên bản đồng bộ (fallback deterministic, không
     * bịa dữ liệu). Sự kiện {@code token} chỉ là bản xem trước; client ghi đè bằng
     * {@code done}.
     */
    @Operation(summary = "AI Book Advisor streaming qua SSE (text/event-stream)")
    @PostMapping(value = "/search/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter searchStream(@Valid @RequestBody AiAdvisorRequest request) {
        UUID userId = CurrentUser.idOrNull();
        SseEmitter emitter = new SseEmitter(120_000L);
        SSE_EXECUTOR.execute(() -> {
            try {
                emitter.send(SseEmitter.event().name("conn").data("ok"));
                AiAdvisorResponse result = advisorService.advise(userId, request, stage -> {
                    try {
                        emitter.send(SseEmitter.event().name("stage").data(Map.of("stage", stage)));
                    } catch (Exception ex) {
                        log.trace("SSE: không gửi được stage {}: {}", stage, ex.getMessage());
                    }
                }, token -> {
                    try {
                        emitter.send(SseEmitter.event().name("token").data(Map.of("text", token)));
                    } catch (Exception ex) {
                        log.trace("SSE: không gửi được token: {}", ex.getMessage());
                    }
                });
                emitter.send(SseEmitter.event().name("done").data(result));
                emitter.complete();
            } catch (Exception ex) {
                log.warn("SSE advisor thất bại: {}", ex.getMessage());
                try {
                    emitter.send(SseEmitter.event().name("error")
                            .data(Map.of("code", "AI_STREAM_ERROR",
                                    "message", "Không thể hoàn tất tư vấn, vui lòng thử lại.")));
                } catch (Exception sendEx) {
                    log.trace("SSE: không gửi được error event: {}", sendEx.getMessage());
                }
                emitter.complete();
            }
        });
        return emitter;
    }

    /** Alias theo docs/07 §7 (giữ tương thích tài liệu API). */
    @Operation(summary = "Alias của /api/ai/search")
    @PostMapping("/advisor")
    public AiAdvisorResponse advisor(@Valid @RequestBody AiAdvisorRequest request) {
        return advisorService.advise(CurrentUser.idOrNull(), request);
    }

    @Operation(summary = "PDF RAG: trả lời dựa trên nội dung tài liệu của sách (có trích dẫn)")
    @PostMapping("/rag")
    public RagAnswerResponse rag(@Valid @RequestBody RagQueryRequest request) {
        return ragAnswerService.answer(CurrentUser.id(), request);
    }

    /**
     * Phân tích ảnh/file đính kèm để dùng chung với AI advisor (đa phương thức): ảnh →
     * vision LLM đọc nội dung; PDF/TXT/MD → trích văn bản. Trả về nội dung dạng text mà
     * client gửi kèm vào {@link AiAdvisorRequest#attachments()} của /ai/search.
     */
    @Operation(summary = "Phân tích ảnh/file đính kèm (vision/text) cho AI advisor")
    @PostMapping(value = "/attachments/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AttachmentAnalysis analyzeAttachment(@RequestParam("file") MultipartFile file) {
        return attachmentService.analyze(file);
    }

    @Operation(summary = "Danh sách hội thoại của tôi (ADMIN: tất cả + lọc theo kind/q)")
    @GetMapping("/conversations")
    public PageResponse<AiConversationService.ConversationView> conversations(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String q) {
        return conversationService.list(CurrentUser.id(), CurrentUser.isAdmin(), page, size, kind, q);
    }

    @Operation(summary = "Chi tiết hội thoại + messages")
    @GetMapping("/conversations/{id}")
    public AiConversationService.ConversationDetailView conversation(@PathVariable UUID id) {
        return conversationService.detail(CurrentUser.id(), CurrentUser.isAdmin(), id);
    }

    @Operation(summary = "Xoá một cuộc trò chuyện AI")
    @DeleteMapping("/conversations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteConversation(@PathVariable UUID id) {
        conversationService.delete(CurrentUser.id(), CurrentUser.isAdmin(), id);
    }

    @Operation(summary = "Xoá toàn bộ lịch sử trò chuyện AI của tôi")
    @DeleteMapping("/conversations")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearMyConversations() {
        conversationService.clearAll(CurrentUser.id());
    }

    /**
     * Thumbs up/down cho câu trả lời AI (docs/08 §7): body {@code {"feedback": "LIKE"|"DISLIKE"|""}}.
     * Không tốn LLM; dùng để đo chất lượng câu trả lời theo lượt.
     */
    @Operation(summary = "Ghi nhận feedback (thumbs) cho câu trả lời AI")
    @PostMapping("/messages/{messageId}/feedback")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void feedback(@PathVariable UUID messageId,
                         @RequestBody Map<String, String> body) {
        conversationService.setFeedback(CurrentUser.id(), messageId,
                body == null ? null : body.get("feedback"));
    }
}
