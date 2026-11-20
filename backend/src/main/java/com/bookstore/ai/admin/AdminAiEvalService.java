package com.bookstore.ai.admin;

import com.bookstore.ai.conversation.AiConversationService;
import com.bookstore.ai.rag.RagAnswerResponse;
import com.bookstore.ai.rag.RagAnswerService;
import com.bookstore.ai.rag.RagQueryRequest;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.document.Document;
import com.bookstore.document.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Chạy đánh giá RAG ngay trên production (docs/09 §8, Phase 9): lấy tối đa vài tài liệu
 * đã index thành công rồi hỏi các câu hỏi chuẩn, đo tỉ lệ có căn cứ (grounded) và độ trễ.
 *
 * <p>Khác bộ eval trong test (dataset cố định): runner này dùng tài liệu THẬT đang có trong
 * hệ thống nên admin bấm là thấy chất lượng hiện tại. Các lượt hỏi tạm được dọn khỏi lịch
 * sử hội thoại sau khi chạy để không làm nhiễu dữ liệu.
 */
@Service
public class AdminAiEvalService {

    private static final Logger log = LoggerFactory.getLogger(AdminAiEvalService.class);

    /** User tổng hợp cho các lượt eval — hội thoại sinh ra sẽ được xoá sau khi chạy. */
    private static final UUID EVAL_USER = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final int MAX_DOCUMENTS = 3;
    private static final int MIN_ANSWER_LENGTH = 20;

    private static final List<String> QUESTIONS = List.of(
            "Tóm tắt ngắn gọn nội dung chính của tài liệu.",
            "Những chủ đề hoặc khái niệm quan trọng nhất được đề cập trong tài liệu là gì?");

    private final DocumentRepository documentRepository;
    private final RagAnswerService ragAnswerService;
    private final AiConversationService conversationService;

    public AdminAiEvalService(DocumentRepository documentRepository,
                              RagAnswerService ragAnswerService,
                              AiConversationService conversationService) {
        this.documentRepository = documentRepository;
        this.ragAnswerService = ragAnswerService;
        this.conversationService = conversationService;
    }

    public AiEvalReport run() {
        List<Document> documents = documentRepository
                .findByDeletedFalseOrderByCreatedAtDesc(PageRequest.of(0, 20)).getContent().stream()
                .filter(doc -> doc.getSyncStatus() == SyncStatus.COMPLETED && doc.getChunkCount() != null
                        && doc.getChunkCount() > 0)
                .limit(MAX_DOCUMENTS)
                .toList();

        List<AiEvalReport.Case> cases = new ArrayList<>();
        List<UUID> createdConversations = new ArrayList<>();
        long totalLatency = 0L;
        int passed = 0;
        int grounded = 0;
        int noContext = 0;
        int fallback = 0;

        try {
            for (Document document : documents) {
                for (String question : QUESTIONS) {
                    AiEvalReport.Case evalCase = runCase(document, question, createdConversations);
                    cases.add(evalCase);
                    totalLatency += evalCase.latencyMs();
                    if (evalCase.passed()) {
                        passed++;
                    }
                    if (evalCase.grounded()) {
                        grounded++;
                    }
                    if (evalCase.noContext()) {
                        noContext++;
                    }
                    if (evalCase.usedFallback()) {
                        fallback++;
                    }
                }
            }
        } finally {
            cleanup(createdConversations);
        }

        int total = cases.size();
        double groundedRate = total == 0 ? 0.0 : (double) grounded / total;
        double avgLatency = total == 0 ? 0.0 : (double) totalLatency / total;
        log.info("Admin AI eval: total={} passed={} grounded={} (rate={}) avgLatency={}ms",
                total, passed, grounded, groundedRate, avgLatency);
        return new AiEvalReport(total, passed, grounded, noContext, fallback,
                groundedRate, avgLatency, totalLatency, documents.size(), cases);
    }

    private AiEvalReport.Case runCase(Document document, String question, List<UUID> createdConversations) {
        long start = System.currentTimeMillis();
        try {
            RagAnswerResponse response = ragAnswerService.answer(EVAL_USER,
                    new RagQueryRequest(question, document.getBookId(), document.getId(), null));
            long latency = System.currentTimeMillis() - start;
            if (response.meta() != null && response.meta().conversationId() != null) {
                createdConversations.add(response.meta().conversationId());
            }
            int sourceCount = response.sources() == null ? 0 : response.sources().size();
            String answer = response.answer() == null ? "" : response.answer().trim();
            boolean hasGrounded = !response.noContext() && sourceCount > 0;
            boolean pass = !response.usedFallback() && hasGrounded && answer.length() >= MIN_ANSWER_LENGTH;
            String note = response.usedFallback()
                    ? "Fallback deterministic (LLM/retrieval lỗi): " + response.fallbackReason()
                    : hasGrounded ? "Có trích dẫn nguồn" : "Không đủ ngữ cảnh trong tài liệu";
            return new AiEvalReport.Case(document.getId(), document.getBookId(), document.getOriginalName(),
                    question, pass, hasGrounded, response.noContext(), response.usedFallback(),
                    sourceCount, latency, note);
        } catch (Exception ex) {
            long latency = System.currentTimeMillis() - start;
            return new AiEvalReport.Case(document.getId(), document.getBookId(), document.getOriginalName(),
                    question, false, false, false, true, 0, latency,
                    "Lỗi khi chạy: " + ex.getMessage());
        }
    }

    private void cleanup(List<UUID> conversationIds) {
        for (UUID id : conversationIds) {
            try {
                conversationService.delete(EVAL_USER, true, id);
            } catch (Exception ex) {
                log.debug("Không dọn được hội thoại eval {}: {}", id, ex.getMessage());
            }
        }
    }
}