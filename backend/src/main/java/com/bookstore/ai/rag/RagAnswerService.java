package com.bookstore.ai.rag;

import com.bookstore.ai.admin.RuntimeAiConfig;
import com.bookstore.ai.conversation.AiConversationService;
import com.bookstore.ai.llm.LlmException;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.llm.LlmRequest;
import com.bookstore.ai.metrics.RagMetrics;
import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.ai.ratelimit.AiRateLimiter;
import com.bookstore.book.BookRepository;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.config.RagProperties;
import com.bookstore.document.DocumentRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bộ điều phối PDF RAG (docs/09 §2.9, §4): rate limit → guard bản quyền → retrieval →
 * LLM tổng hợp → kiểm chứng trích dẫn → lưu hội thoại. Không bao giờ trả nội dung ngoài
 * ngữ cảnh đã truy xuất; lỗi LLM luôn có fallback deterministic.
 */
@Service
public class RagAnswerService {

    private static final Logger log = LoggerFactory.getLogger(RagAnswerService.class);

    private static final int MAX_ATTEMPTS = 2;
    private static final int RECENT_TURNS = 6;

    private final RagRetrievalService retrievalService;
    private final DocumentRepository documentRepository;
    private final BookRepository bookRepository;
    private final AiConversationService conversationService;
    private final AiRateLimiter rateLimiter;
    private final LlmProvider llmProvider;
    private final RagProperties properties;
    private final RuntimeAiConfig runtime;
    private final RagMetrics metrics;
    private final ObjectMapper objectMapper;
    private final SystemDocContextService systemDocContext;

    public RagAnswerService(RagRetrievalService retrievalService,
                            DocumentRepository documentRepository,
                            BookRepository bookRepository,
                            AiConversationService conversationService,
                            AiRateLimiter rateLimiter,
                            LlmProvider llmProvider,
                            RagProperties properties,
                            RuntimeAiConfig runtime,
                            RagMetrics metrics,
                            ObjectMapper objectMapper,
                            SystemDocContextService systemDocContext) {
        this.retrievalService = retrievalService;
        this.documentRepository = documentRepository;
        this.bookRepository = bookRepository;
        this.conversationService = conversationService;
        this.rateLimiter = rateLimiter;
        this.llmProvider = llmProvider;
        this.properties = properties;
        this.runtime = runtime;
        this.metrics = metrics;
        this.objectMapper = objectMapper;
        this.systemDocContext = systemDocContext;
    }

    public RagAnswerResponse answer(UUID userId, RagQueryRequest request) {
        long start = System.currentTimeMillis();
        rateLimiter.check(userId);
        String question = request.question().trim();
        if (question.length() > properties.maxQuestionLength()) {
            throw new BadRequestException("Câu hỏi tối đa " + properties.maxQuestionLength() + " ký tự.");
        }
        validateRefs(request);

        if (CopyrightGuard.requestsReproduction(question)) {
            log.info("RAG từ chối yêu cầu sao chép bản quyền: user={}", userId);
            metrics.recordRagRefused();
            return finish(userId, request, CopyrightGuard.REFUSAL_MESSAGE, List.of(),
                    false, false, null, 0, start);
        }

        RagContext context = retrievalService.retrieve(question, request.bookId(), request.documentId());
        List<RagChunk> systemChunks = request.documentId() == null ? systemDocContext.chunks() : List.of();
        List<RagChunk> combined = new ArrayList<>(systemChunks.size() + context.chunks().size());
        combined.addAll(systemChunks);
        combined.addAll(context.chunks());
        int retrieved = combined.size();
        if (combined.isEmpty()) {
            log.info("RAG không tìm thấy ngữ cảnh: user={} fallbackReason={}", userId, context.fallbackReason());
            metrics.recordRagNoContext();
            boolean degraded = context.fallbackReason() != null
                    && !"NO_HITS".equals(context.fallbackReason()) && !"STALE_HITS".equals(context.fallbackReason());
            if (degraded) {
                metrics.recordRagError();
            }
            return finish(userId, request, AiPromptTemplates.RAG_NO_CONTEXT_MESSAGE, List.of(),
                    true, degraded, context.fallbackReason(), retrieved, start);
        }

        ContextPayload payload = buildContextJson(combined, properties.maxContextChars());
        try {
            List<String> history = conversationService.recentTurns(
                    userId, request.conversationId(), RECENT_TURNS);
            ParsedAnswer parsed = synthesizeWithRetry(question, payload.json(), history, payload.chunks());
            metrics.recordRagQuery(elapsedMs(start));
            return finish(userId, request, parsed.answer(), parsed.sources(), false, false, null,
                    retrieved, start);
        } catch (RagEmptyAnswerException ex) {
            log.warn("RAG: LLM trả answer rỗng hết lượt retry, fallback deterministic: {}", ex.getMessage());
            metrics.recordRagFallback();
            metrics.recordRagError();
            return finish(userId, request, fallbackAnswer(payload.chunks()), toSources(payload.chunks()),
                    false, true, "RAG_EMPTY_ANSWER", retrieved, start);
        } catch (LlmException ex) {
            log.warn("RAG: LLM lỗi hết lượt retry, fallback deterministic: {}", ex.getMessage());
            metrics.recordRagFallback();
            metrics.recordRagError();
            return finish(userId, request, fallbackAnswer(payload.chunks()), toSources(payload.chunks()),
                    false, true, "RAG_LLM_FAILED", retrieved, start);
        }
    }

    private static final class RagEmptyAnswerException extends LlmException {
        private RagEmptyAnswerException(String message) {
            super(message);
        }
    }

    /** Gọi LLM tổng hợp tối đa {@code MAX_ATTEMPTS} lần; retry khi lỗi hoặc answer rỗng/malformed. */
    private ParsedAnswer synthesizeWithRetry(String question, String contextJson, List<String> history,
                                             List<RagChunk> context) throws LlmException {
        String userPrompt = AiPromptTemplates.ragAnswerUser(question, contextJson, history);
        LlmException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                ParsedAnswer parsed = parseAndValidate(llmProvider.complete(new LlmRequest(
                        AiPromptTemplates.ragAnswerSystem(), userPrompt, true)).content(), context);
                if (parsed.answer() != null && !parsed.answer().isBlank()) {
                    return parsed;
                }
                log.warn("RAG: LLM trả answer rỗng (lần {}), thử lại", attempt);
            } catch (LlmException ex) {
                last = ex;
                log.warn("RAG: LLM tổng hợp lỗi (lần {}): {}", attempt, ex.getMessage());
            }
        }
        throw last == null ? new RagEmptyAnswerException("LLM không trả câu trả lời hợp lệ.") : last;
    }

    /** Kiểm tra tham chiếu sách/tài liệu tồn tại và khớp (tránh truy cập dữ liệu tuỳ tiện). */
    private void validateRefs(RagQueryRequest request) {
        if (request.bookId() != null
                && !bookRepository.findActiveById(request.bookId()).isPresent()) {
            throw new NotFoundException("Không tìm thấy sách liên quan.");
        }
        if (request.documentId() != null) {
            var document = documentRepository.findActiveById(request.documentId())
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy tài liệu liên quan."));
            if (request.bookId() != null && document.getBookId() != null
                    && !document.getBookId().equals(request.bookId())) {
                throw new BadRequestException("Tài liệu không thuộc về sách được chỉ định.");
            }
        }
    }

    private ParsedAnswer parseAndValidate(String content, List<RagChunk> context) {
        JsonNode root = extractJson(content);
        if (root == null) {
            return ParsedAnswer.invalid();
        }
        String answer = root.path("answer").asText("").trim();
        Set<String> allowed = new HashSet<>();
        for (RagChunk chunk : context) {
            allowed.add(citeKey(chunk.documentId(), chunk.page(), chunk.chunkIndex()));
        }
        List<RagAnswerResponse.Source> sources = new ArrayList<>();
        JsonNode citedSources = root.path("citedSources");
        if (citedSources.isArray()) {
            for (JsonNode cite : citedSources) {
                if (cite.isMissingNode() || !cite.isObject()) {
                    continue;
                }
                String documentId = cite.path("documentId").asText(null);
                int page = cite.path("page").asInt(0);
                int chunkIndex = cite.path("chunkIndex").asInt(-1);
                if (documentId == null || !allowed.contains(citeKey(documentId, page, chunkIndex))) {
                    log.debug("RAG: bỏ trích dẫn không nằm trong ngữ cảnh: {}/{}/{}", documentId, page, chunkIndex);
                    continue;
                }
                RagChunk match = findChunk(context, documentId, page, chunkIndex);
                if (match != null) {
                    sources.add(new RagAnswerResponse.Source(match.documentId(), match.bookId(),
                            match.page(), match.chunkIndex(), match.score()));
                }
            }
        }
        return new ParsedAnswer(answer, sources);
    }

    private RagChunk findChunk(List<RagChunk> context, String documentId, int page, int chunkIndex) {
        for (RagChunk chunk : context) {
            if (chunk.documentId().toString().equals(documentId)
                    && chunk.page() == page && chunk.chunkIndex() == chunkIndex) {
                return chunk;
            }
        }
        return null;
    }

    private static String citeKey(UUID documentId, int page, int chunkIndex) {
        return citeKey(documentId.toString(), page, chunkIndex);
    }

    private static String citeKey(String documentId, int page, int chunkIndex) {
        return documentId + ":" + page + ":" + chunkIndex;
    }

    /** Parse JSON từ LLM, chịu được markdown fence mà một số model thêm vào. */
    private JsonNode extractJson(String content) {
        if (content == null || content.isBlank()) {
            return null;
        }
        String candidate = content;
        int fence = candidate.indexOf("```");
        if (fence >= 0) {
            candidate = candidate.replaceAll("```\\w*", "").replace("```", "").trim();
        }
        int braceStart = candidate.indexOf('{');
        int braceEnd = candidate.lastIndexOf('}');
        if (braceStart >= 0 && braceEnd >= braceStart) {
            candidate = candidate.substring(braceStart, braceEnd + 1);
        }
        try {
            return objectMapper.readTree(candidate);
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * Xây ngữ cảnh JSON cho LLM. Tài liệu hệ thống ({@code bookId = null}) LUÔN được giữ
     * trong ngữ cảnh (chính sách/quy định phải có mặt với mọi câu hỏi); các chunk truy hồi
     * theo vector được xếp theo điểm và cắt theo hạn mức topK/đa dạng như cũ. Khi vượt
     * {@code maxContextChars}, cắt chunk truy hồi điểm thấp trước, chỉ cắt tài liệu hệ thống
     * khi vẫn còn quá dài.
     */
    private ContextPayload buildContextJson(List<RagChunk> chunks, int maxContextChars) {
        List<RagChunk> systemChunks = new ArrayList<>();
        List<RagChunk> retrieved = new ArrayList<>();
        for (RagChunk chunk : chunks) {
            if (chunk.bookId() == null) {
                systemChunks.add(chunk);
            } else {
                retrieved.add(chunk);
            }
        }

        List<RagChunk> ranked = rankByScore(retrieved);
        boolean multiDocument = ranked.stream().map(RagChunk::documentId).distinct().count() > 1;
        List<RagChunk> budgeted = new ArrayList<>(systemChunks);
        Map<UUID, Integer> countByDocument = new HashMap<>();
        for (RagChunk chunk : ranked) {
            if (budgeted.size() - systemChunks.size() >= runtime.effectiveRagTopK()) {
                break;
            }
            if (multiDocument) {
                int count = countByDocument.getOrDefault(chunk.documentId(), 0);
                if (count >= properties.maxChunksPerDocument()) {
                    continue;
                }
                countByDocument.put(chunk.documentId(), count + 1);
            }
            budgeted.add(chunk);
        }

        String json = toChunksJson(budgeted);
        while (json.length() > maxContextChars && budgeted.size() > systemChunks.size()) {
            budgeted.remove(budgeted.size() - 1);
            json = toChunksJson(budgeted);
        }
        while (json.length() > maxContextChars && budgeted.size() > 1) {
            budgeted.remove(budgeted.size() - 1);
            json = toChunksJson(budgeted);
        }
        return new ContextPayload(json, budgeted);
    }

    /** Sắp xếp chunk theo similarity giảm dần (ổn định theo thứ tự xuất hiện để không xáo trộn). */
    private static List<RagChunk> rankByScore(List<RagChunk> chunks) {
        Map<UUID, Integer> firstIndex = new HashMap<>();
        for (int i = 0; i < chunks.size(); i++) {
            firstIndex.putIfAbsent(chunks.get(i).documentId(), i);
        }
        List<RagChunk> ranked = new ArrayList<>(chunks);
        ranked.sort((a, b) -> {
            int byScore = Double.compare(b.score(), a.score());
            return byScore != 0 ? byScore
                    : Integer.compare(firstIndex.get(a.documentId()), firstIndex.get(b.documentId()));
        });
        return ranked;
    }

    private String toChunksJson(List<RagChunk> chunks) {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode array = root.putArray("chunks");
        for (RagChunk chunk : chunks) {
            ObjectNode node = array.addObject();
            node.put("documentId", chunk.documentId().toString());
            node.put("bookId", chunk.bookId() == null ? "" : chunk.bookId().toString());
            String title = chunk.bookTitle() != null ? chunk.bookTitle()
                    : (chunk.documentName() == null ? "" : chunk.documentName());
            node.put("bookTitle", title);
            node.put("page", chunk.page());
            node.put("chunkIndex", chunk.chunkIndex());
            node.put("text", chunk.content());
        }
        return root.toString();
    }

    private List<RagAnswerResponse.Source> toSources(List<RagChunk> chunks) {
        List<RagAnswerResponse.Source> sources = new ArrayList<>();
        Set<UUID> seenDocs = new HashSet<>();
        for (RagChunk chunk : chunks) {
            if (seenDocs.size() >= runtime.effectiveRagTopK()) {
                break;
            }
            seenDocs.add(chunk.documentId());
            sources.add(new RagAnswerResponse.Source(chunk.documentId(), chunk.bookId(),
                    chunk.page(), chunk.chunkIndex(), chunk.score()));
        }
        return sources;
    }

    private String fallbackAnswer(List<RagChunk> chunks) {
        String snippet = chunks.isEmpty() ? null : chunks.get(0).content();
        return AiPromptTemplates.ragFallbackMessage(snippet);
    }

    private RagAnswerResponse finish(UUID userId,
                                     RagQueryRequest request,
                                     String answer,
                                     List<RagAnswerResponse.Source> sources,
                                     boolean noContext,
                                     boolean usedFallback,
                                     String fallbackReason,
                                     int retrievedCount,
                                     long start) {
        UUID storedConversationId = null;
        try {
            storedConversationId = conversationService.recordRagTurn(
                    userId, request.conversationId(), request.question(), answer, noContext, usedFallback, sources);
        } catch (Exception ex) {
            log.warn("RAG: không lưu được hội thoại: {}", ex.getMessage());
        }
        long latency = elapsedMs(start);
        RagAnswerResponse.RagMeta meta = new RagAnswerResponse.RagMeta(
                llmProvider.provider(), llmProvider.model(), retrievedCount, latency, storedConversationId);
        log.info("RAG kết thúc: retrieved={} noContext={} usedFallback={} latencyMs={}",
                retrievedCount, noContext, usedFallback, latency);
        return new RagAnswerResponse(answer, sources, noContext, usedFallback, fallbackReason, meta);
    }

    /** Kết quả parse + kiểm chứng câu trả lời LLM. */
    private record ParsedAnswer(String answer, List<RagAnswerResponse.Source> sources) {

        static ParsedAnswer invalid() {
            return new ParsedAnswer(null, List.of());
        }
    }

    /** Ngữ cảnh đã đưa vào prompt: JSON cho LLM và tập chunk thực tế (dùng để kiểm chứng trích dẫn). */
    private record ContextPayload(String json, List<RagChunk> chunks) {
    }

    private static long elapsedMs(long start) {
        return Math.max(0, System.currentTimeMillis() - start);
    }
}