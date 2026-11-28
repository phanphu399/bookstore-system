package com.bookstore.ai.conversation;

import com.bookstore.ai.advisor.AiAdvisorResponse;
import com.bookstore.ai.rag.RagAnswerResponse;
import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.NotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lưu/đọc hội thoại AI (docs/08 §7) — dùng schema sẵn có {@code ai_conversations/ai_messages}.
 *
 * <p>Mỗi request lưu 1 lượt user + 1 lượt assistant (advisor kèm {@code sourceIds}/snapshot,
 * RAG kèm document nguồn) để audit và tái dựng lịch sử. Multi-turn memory được cấp qua
 * {@link #recentTurns}: lấy {@code RECENT_TURNS} lượt gần nhất để nạp vào prompt LLM của
 * advisor (trích tiêu chí + xếp hạng) và tổng hợp RAG (docs/08 §10.6).
 */
@Service
public class AiConversationService {

    private static final Logger log = LoggerFactory.getLogger(AiConversationService.class);

    private static final int MAX_TITLE_LENGTH = 200;
    /** Giới hạn nội dung tệp đính kèm đưa vào lịch sử (tránh phình prompt các lượt sau). */
    private static final int MAX_HISTORY_ATTACHMENT_CHARS = 4_000;

    private final AiConversationRepository conversationRepository;
    private final AiMessageRepository messageRepository;
    private final ObjectMapper objectMapper;
    /** Nhật ký lượt hỏi trợ lý AI (V54) — ghi một bản ghi cho mỗi lượt, không theo token. */
    private final AuditService auditService;

    public AiConversationService(AiConversationRepository conversationRepository,
                                 AiMessageRepository messageRepository,
                                 ObjectMapper objectMapper,
                                 AuditService auditService) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.objectMapper = objectMapper;
        this.auditService = auditService;
    }

    /**
     * Lưu một lượt advisor; trả về conversationId (tạo mới nếu chưa có).
     * Toàn bộ {@code response} được lưu vào {@code meta} của message ASSISTANT để
     * frontend có thể tái dựng lịch sử đầy đủ (gồm cả thẻ sách) trên thiết bị khác.
     */
    @Transactional
    public UUID recordAdvisorTurn(UUID userId,
                                  UUID conversationId,
                                  String query,
                                  AiAdvisorResponse response) {
        return recordAdvisorTurn(userId, conversationId, query, response, null);
    }

    /**
     * Ghi lượt advisor kèm nội dung ảnh/file đã trích xuất. Lưu vào {@code meta} của tin
     * nhắn USER để {@link #recentTurns} đưa vào ngữ cảnh cho các câu hỏi tiếp nối — nếu
     * không, người dùng phải đính kèm lại tệp cho mỗi câu hỏi.
     */
    @Transactional
    public UUID recordAdvisorTurn(UUID userId,
                                  UUID conversationId,
                                  String query,
                                  AiAdvisorResponse response,
                                  String attachmentText) {
        AiConversation conversation = resolveConversation(userId, conversationId, query, AiKind.ADVISOR);
        Map<String, Object> userMeta = new LinkedHashMap<>();
        if (attachmentText != null && !attachmentText.isBlank()) {
            userMeta.put("attachmentText", truncateForHistory(attachmentText));
        }
        saveMessage(conversation.getId(), AiMessageRole.USER, query,
                userMeta.isEmpty() ? null : toJson(userMeta));
        List<UUID> sourceIds = response.recommendations() == null ? List.of()
                : response.recommendations().stream().map(r -> r.book().id()).toList();
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("sourceIds", sourceIds);
        meta.put("usedFallback", response.usedFallback());
        meta.put("advisor", response);
        saveMessage(conversation.getId(), AiMessageRole.ASSISTANT, response.message(), toJson(meta));
        conversation.setUpdatedAt(Instant.now());
        conversationRepository.save(conversation);
        // Một lượt hỏi = một bản ghi, đã ghi sau khi cả hai tin nhắn được lưu.
        auditChat(conversation, AiKind.ADVISOR);
        return conversation.getId();
    }

    /**
     * Lưu một lượt RAG (kind=RAG); trả về conversationId (tạo mới nếu chưa có).
     * Track nguồn trích dẫn + noContext + fallback trong meta cho audit (docs/09 §5).
     */
    @Transactional
    public UUID recordRagTurn(UUID userId,
                              UUID conversationId,
                              String question,
                              String answer,
                              boolean noContext,
                              boolean usedFallback,
                              List<RagAnswerResponse.Source> sources) {
        AiConversation conversation = resolveConversation(userId, conversationId, question, AiKind.RAG);
        saveMessage(conversation.getId(), AiMessageRole.USER, question, null);
        List<UUID> documentIds = sources == null ? List.of()
                : sources.stream().map(RagAnswerResponse.Source::documentId).distinct().toList();
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("sourceDocumentIds", documentIds);
        meta.put("sourceCount", sources == null ? 0 : sources.size());
        meta.put("noContext", noContext);
        meta.put("usedFallback", usedFallback);
        saveMessage(conversation.getId(), AiMessageRole.ASSISTANT, answer, toJson(meta));
        conversation.setUpdatedAt(Instant.now());
        conversationRepository.save(conversation);
        auditChat(conversation, AiKind.RAG);
        return conversation.getId();
    }

    @Transactional(readOnly = true)
    public PageResponse<ConversationView> list(UUID userId, boolean admin, int page, int size) {
        return list(userId, admin, page, size, null, null);
    }

    /**
     * Danh sách hội thoại phân trang. Admin xem tất cả và lọc được theo loại + từ khoá
     * (khớp tiêu đề hoặc email người dùng); user thường chỉ thấy hội thoại của mình.
     */
    @Transactional(readOnly = true)
    public PageResponse<ConversationView> list(UUID userId, boolean admin, int page, int size,
                                               String kind, String query) {
        PageRequest pageable = PageRequest.of(Math.max(page - 1, 0), Math.min(Math.max(size, 1), 100));
        Page<AiConversation> result;
        if (admin) {
            AiKind kindFilter = parseKind(kind);
            String q = query == null || query.isBlank() ? null : query.trim();
            result = conversationRepository.adminSearch(kindFilter, q, pageable);
        } else {
            result = conversationRepository.findByUserIdOrderByUpdatedAtDesc(userId, pageable);
        }
        return PageResponse.from(result, ConversationView::of);
    }

    private AiKind parseKind(String kind) {
        if (kind == null || kind.isBlank()) {
            return null;
        }
        try {
            return AiKind.valueOf(kind.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    @Transactional(readOnly = true)
    public ConversationDetailView detail(UUID userId, boolean admin, UUID conversationId) {
        AiConversation conversation = admin
                ? conversationRepository.findById(conversationId)
                        .orElseThrow(() -> new NotFoundException("Không tìm thấy hội thoại."))
                : conversationRepository.findByIdAndUserId(conversationId, userId)
                        .orElseThrow(() -> new NotFoundException("Không tìm thấy hội thoại."));
        List<MessageView> messages = messageRepository
                .findByConversationIdOrderByCreatedAtAsc(conversation.getId())
                .stream().map(MessageView::of).toList();
        return new ConversationDetailView(ConversationView.of(conversation), messages);
    }

    @Transactional
    public void delete(UUID userId, boolean admin, UUID conversationId) {
        AiConversation conversation = admin
                ? conversationRepository.findById(conversationId)
                        .orElseThrow(() -> new NotFoundException("Không tìm thấy hội thoại."))
                : conversationRepository.findByIdAndUserId(conversationId, userId)
                        .orElseThrow(() -> new NotFoundException("Không tìm thấy hội thoại hoặc không thuộc về bạn."));
        conversationRepository.delete(conversation);
    }

    @Transactional
    public void clearAll(UUID userId) {
        List<AiConversation> list = conversationRepository.findByUserId(userId);
        if (!list.isEmpty()) {
            conversationRepository.deleteAll(list);
        }
    }

    /**
     * Lịch sử {@code maxTurns} lượt gần nhất (chuỗi "Người dùng: ..." / "Trợ lý: ...") để nạp
     * ngữ cảnh đa lượt cho LLM. Chỉ đọc hội thoại thuộc về {@code userId}; trả về rỗng khi chưa
     * có conversationId, không sở hữu hoặc chưa có lượt nào.
     */
    @Transactional(readOnly = true)
    public List<String> recentTurns(UUID userId, UUID conversationId, int maxTurns) {
        if (conversationId == null || maxTurns <= 0) {
            return List.of();
        }
        if (conversationRepository.findByIdAndUserId(conversationId, userId).isEmpty()) {
            return List.of();
        }
        List<AiMessage> messages = messageRepository
                .findByConversationIdOrderByCreatedAtAsc(conversationId);
        if (messages.size() > maxTurns) {
            messages = messages.subList(messages.size() - maxTurns, messages.size());
        }
        List<String> context = new ArrayList<>(messages.size());
        for (AiMessage message : messages) {
            String content = message.getContent();
            if (content == null || content.isBlank()) {
                continue;
            }
            String speaker = message.getRole() == AiMessageRole.USER ? "Người dùng" : "Trợ lý";
            StringBuilder turn = new StringBuilder(speaker).append(": ").append(content.trim());
            if (message.getRole() == AiMessageRole.USER && message.getMeta() != null && !message.getMeta().isBlank()) {
                try {
                    com.fasterxml.jackson.databind.JsonNode metaNode = objectMapper.readTree(message.getMeta());
                    String attachmentText = metaNode.path("attachmentText").asText("");
                    if (!attachmentText.isBlank()) {
                        turn.append("\n  [Nội dung tệp đính kèm: ")
                                .append(attachmentText, 0,
                                        Math.min(attachmentText.length(), MAX_HISTORY_ATTACHMENT_CHARS))
                                .append(']');
                    }
                } catch (Exception ex) {
                    log.trace("Không đọc được tệp đính kèm trong lịch sử: {}", ex.getMessage());
                }
            }
            if (message.getRole() == AiMessageRole.ASSISTANT && message.getMeta() != null && !message.getMeta().isBlank()) {
                try {
                    com.fasterxml.jackson.databind.JsonNode metaNode = objectMapper.readTree(message.getMeta());
                    com.fasterxml.jackson.databind.JsonNode recsNode = metaNode.path("advisor").path("recommendations");
                    if (recsNode.isArray() && !recsNode.isEmpty()) {
                        turn.append("\n  [Sách đã đề xuất trong lượt này:");
                        int idx = 1;
                        for (com.fasterxml.jackson.databind.JsonNode rec : recsNode) {
                            com.fasterxml.jackson.databind.JsonNode b = rec.path("book");
                            String title = b.path("title").asText("");
                            double price = b.hasNonNull("price") ? b.path("price").asDouble() : 0.0;
                            String author = b.path("author").path("name").asText("");
                            String level = b.path("level").asText("");
                            double rating = b.hasNonNull("ratingAvg") ? b.path("ratingAvg").asDouble() : 0.0;
                            turn.append(String.format(java.util.Locale.US, "\n    %d. \"%s\"", idx++, title));
                            if (!author.isBlank()) turn.append(" - Tác giả: ").append(author);
                            if (price > 0) turn.append(String.format(java.util.Locale.US, " - Giá: %,.0f đ", price));
                            if (!level.isBlank() && !"null".equalsIgnoreCase(level)) turn.append(" - Cấp độ: ").append(level);
                            if (rating > 0) turn.append(String.format(java.util.Locale.US, " - Đánh giá: %.1f/5", rating));
                        }
                        turn.append("\n  ]");
                    }
                } catch (Exception ex) {
                    // bỏ qua lỗi đọc meta
                }
            }
            context.add(turn.toString());
        }
        return context;
    }

    /**
     * Ghi nhận thumbs up/down cho câu trả lời AI (docs/08 §7). Không tính thêm chi phí LLM:
     * chỉ cập nhật cột {@code feedback}, payload nhỏ. Bắt buộc sở hữu hội thoại chứa message.
     */
    @Transactional
    public void setFeedback(UUID userId, UUID messageId, String feedback) {
        AiMessage message = messageRepository.findById(messageId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tin nhắn."));
        if (message.getRole() != AiMessageRole.ASSISTANT) {
            throw new BadRequestException("Chỉ có thể đánh giá câu trả lời của trợ lý.");
        }
        if (conversationRepository.findByIdAndUserId(message.getConversationId(), userId).isEmpty()) {
            throw new NotFoundException("Không tìm thấy tin nhắn hoặc không thuộc về bạn.");
        }
        String normalized = feedback == null || feedback.isBlank() ? null : feedback.trim().toUpperCase();
        if (normalized != null && !"LIKE".equals(normalized) && !"DISLIKE".equals(normalized)) {
            throw new BadRequestException("Giá trị feedback không hợp lệ (chấp nhận LIKE/DISLIKE hoặc để trống).");
        }
        message.setFeedback(normalized);
        messageRepository.save(message);
    }

    private AiConversation resolveConversation(UUID userId, UUID conversationId, String query, AiKind kind) {
        if (conversationId == null) {
            AiConversation conversation = new AiConversation();
            conversation.setUserId(userId);
            conversation.setKind(kind);
            conversation.setTitle(truncate(query));
            return conversationRepository.save(conversation);
        }
        AiConversation conversation = conversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> new BadRequestException("Hội thoại không tồn tại hoặc không thuộc về bạn."));
        if (!conversation.getKind().equals(kind)) {
            throw new BadRequestException("Hội thoại không thuộc loại yêu cầu ("
                    + kind.name() + ").");
        }
        if (conversation.getTitle() == null || conversation.getTitle().isBlank()) {
            conversation.setTitle(truncate(query));
        }
        return conversation;
    }

    private void saveMessage(UUID conversationId, AiMessageRole role, String content, String meta) {
        AiMessage message = new AiMessage();
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setContent(content == null ? "" : content);
        message.setMeta(meta);
        messageRepository.save(message);
    }

    /**
     * Ghi nhật ký một lượt hỏi trợ lý AI. Chỉ dùng dữ liệu đã nạp sẵn (id + tiêu đề hội
     * thoại) nên không phát sinh truy vấn thêm, và chỉ ghi sau khi tin nhắn đã lưu xong.
     */
    private void auditChat(AiConversation conversation, AiKind kind) {
        String title = conversation.getTitle();
        auditService.record(AuditActions.AI_CHAT, AuditActions.RESOURCE_AI,
                "Hỏi trợ lý AI (hội thoại " + (title == null || title.isBlank() ? "chưa đặt tên" : title) + ")",
                "conversationId=" + conversation.getId() + ", kind=" + kind.name());
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= MAX_TITLE_LENGTH ? trimmed : trimmed.substring(0, MAX_TITLE_LENGTH);
    }

    private String truncateForHistory(String value) {
        String trimmed = value.trim();
        return trimmed.length() <= MAX_HISTORY_ATTACHMENT_CHARS ? trimmed
                : trimmed.substring(0, MAX_HISTORY_ATTACHMENT_CHARS) + "\n… (đã cắt bớt)";
    }

    private String toJson(Map<String, Object> meta) {
        try {
            return objectMapper.writeValueAsString(meta);
        } catch (Exception ex) {
            log.warn("Không serialize được meta hội thoại: {}", ex.getMessage());
            return null;
        }
    }

    /** View gọn cho danh sách hội thoại. */
    public record ConversationView(UUID id, String kind, String title, Instant createdAt, Instant updatedAt) {
        static ConversationView of(AiConversation conversation) {
            return new ConversationView(conversation.getId(), conversation.getKind().name(),
                    conversation.getTitle(), conversation.getCreatedAt(), conversation.getUpdatedAt());
        }
    }

    /** View message (kèm feedback thumbs của user). */
    public record MessageView(UUID id, String role, String content, String meta, String feedback,
                              Instant createdAt) {
        static MessageView of(AiMessage message) {
            return new MessageView(message.getId(), message.getRole().name(),
                    message.getContent(), message.getMeta(), message.getFeedback(), message.getCreatedAt());
        }
    }

    /** Hội thoại + chuỗi message. */
    public record ConversationDetailView(ConversationView conversation, List<MessageView> messages) {
    }
}
