package com.bookstore.ai.advisor;

import com.bookstore.ai.admin.RuntimeAiConfig;
import com.bookstore.ai.criteria.BookCriteria;
import com.bookstore.ai.conversation.AiConversationService;
import com.bookstore.ai.context.UserContext;
import com.bookstore.ai.criteria.ExtractedCriteria;
import com.bookstore.ai.intent.AiIntents;
import com.bookstore.ai.llm.LlmException;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.ai.ratelimit.AiRateLimiter;
import com.bookstore.ai.rag.SystemDocContextService;
import com.bookstore.ai.safety.PrivateQueryGuard;
import com.bookstore.book.BookLevel;
import com.bookstore.book.BookService;
import com.bookstore.book.dto.BookListResponse;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.security.CurrentUser;
import com.bookstore.semantic.SemanticSearchFilter;
import com.bookstore.semantic.SemanticSearchRequest;
import com.bookstore.semantic.SemanticSearchResponse;
import com.bookstore.semantic.SemanticSearchService;
import com.bookstore.user.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Bộ điều phối AI Book Advisor (docs/08 §4) — backend kiểm soát từng bước, LLM chỉ
 * trích tiêu chí và xếp hạng trong candidates thật.
 *
 * <p>Pipeline: rate limit → trích tiêu chí → retrieval (SemanticSearchService, Phase 5)
 * → xếp hạng LLM → validate chống hallucination → hydrate từ PostgreSQL → lưu hội thoại.
 * Mọi lỗi LLM đều có fallback deterministic, không bao giờ bịa dữ liệu (R14).
 */
@Service
public class AiAdvisorService {

    private static final Logger log = LoggerFactory.getLogger(AiAdvisorService.class);

    /** Số lượt hội thoại gần nhất nạp làm ngữ cảnh cho bước trích tiêu chí (multi-turn). */
    private static final int RECENT_TURNS = 4;

    /** Giới hạn tổng độ dài nội dung ảnh/file đính kèm đưa vào prompt LLM. */
    private static final int MAX_ATTACHMENT_CONTEXT_CHARS = 40_000;

    /**
     * Số candidates tối đa đưa vào prompt xếp hạng. Lọc kỹ quá (16–23 candidates) làm
     * prompt lớn → flash-lite sinh lâu hơn timeout 15s → RANKING_FAILED. Xếp hạng chỉ trả
     * về tối đa maxRecommendations (mặc định 5), nên cắt trước N candidate tốt nhất là đủ.
     * Để 8 (thay vì 12) giúp prompt gọn hơn → model sinh nhanh hơn mà vẫn dư ứng viên.
     */
    private static final int RANKING_CANDIDATE_CAP = 8;

    /** Tổng độ dài tối thiểu (sau chuẩn hoá) để coi một chuỗi là tên sách cụ thể, không phải từ chung. */
    private static final int MIN_TITLE_KEY = 4;

    /** Message xếp hạng dưới ngưỡng này coi là rỗng/không dùng được → rơi về template grounded. */
    private static final int MIN_LLM_MESSAGE_CHARS = 12;

    /** Cắt message LLM quá dài (chốt tại ranh giới câu) để giữ nhịp trả lời trên UI. */
    private static final int MAX_LLM_MESSAGE_CHARS = 1400;

    /**
     * Từ khoá thừa khi người dùng nêu tên sách ("cuốn sách X", "tìm X") — loại trước khi
     * truy vấn literal PostgreSQL để còn lại đúng tên sách. (Dữ liệu đã bỏ dấu tiếng Việt.)
     */
    private static final Set<String> TITLE_NOISE = new HashSet<>(List.of(
            "cuon", "quyen", "sach", "tim", "goi", "y", "de", "xuat", "giup", "hay", "nen"));

    /**
     * Hư từ/động từ chung tiếng Việt (đã bỏ dấu) loại khỏi từ khoá FTS khi chưa có tiêu chí,
     * tránh nhồi các từ vô nghĩa vào truy vấn OR làm loãng pool candidates.
     */
    private static final Set<String> QUERY_STOPWORDS = new HashSet<>(List.of(
            "toi", "minh", "ban", "muon", "hoc", "cho", "nguoi", "moi", "cuon", "quyen", "sach", "tim",
            "va", "cua", "co", "la", "gi", "the", "nao", "de", "xuat", "goi", "nen", "hay", "giup",
            "duoi", "tren", "rat", "nhieu", "nhat", "mot", "hai", "ba", "nhung", "cac", "voi", "khi",
            "thi", "nay", "do", "duoc", "can", "ta", "em", "anh", "chi", "ong", "vay", "hieu", "xem",
            "mua", "doc", "sao", "tai", "bang", "trong", "ngoai"));

    /**
     * Cache kết quả advisor (dữ liệu public, bất biến): câu hỏi mới lặp lại trong TTL trả
     * tức thì, không tốn lại lượt LLM. {@code expiresAt} tính theo hệ millis.
     */
    private record CacheEntry(AiAdvisorResponse response, long expiresAt) {
    }

    private static final long CACHE_TTL_MS = 10 * 60_000L;
    private static final int CACHE_MAX_ENTRIES = 2000;
    private final ConcurrentHashMap<String, CacheEntry> responseCache = new ConcurrentHashMap<>();

    /** Cache chỉ áp dụng cho câu mới (không lịch sử/attachments) — tránh ngữ cảnh user khác. */
    private String cacheKey(UUID userId, AiAdvisorRequest request) {
        if (request.conversationId() != null) {
            return null;
        }
        if (request.attachments() != null && !request.attachments().isEmpty()) {
            return null;
        }
        if (request.history() != null && !request.history().isEmpty()) {
            return null;
        }
        String query = request.query() == null ? "" : request.query().trim();
        return "adv|" + userId + "|" + query;
    }

    /** Phát đủ các stage trong tích tắc để SSE trên cache hit vẫn hiển thị mạch lạc. */
    private void emitStages(Consumer<String> stage) {
        if (stage == null) {
            return;
        }
        for (String name : List.of("criteria", "retrieval", "ranking")) {
            emitStage(stage, name);
        }
    }

    private void evictExpired() {
        long now = System.currentTimeMillis();
        responseCache.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
        if (responseCache.size() > CACHE_MAX_ENTRIES) {
            responseCache.clear();
        }
    }

    private final AdvisorLlmService advisorLlmService;
    private final SemanticSearchService semanticSearchService;
    private final AiConversationService conversationService;
    private final AiRateLimiter rateLimiter;
    private final LlmProvider llmProvider;
    private final RuntimeAiConfig runtime;
    private final BookService bookService;
    private final UserService userService;
    private final SystemDocContextService systemDocContext;

    public AiAdvisorService(AdvisorLlmService advisorLlmService,
                            SemanticSearchService semanticSearchService,
                            AiConversationService conversationService,
                            AiRateLimiter rateLimiter,
                            LlmProvider llmProvider,
                            RuntimeAiConfig runtime,
                            BookService bookService,
                            UserService userService,
                            SystemDocContextService systemDocContext) {
        this.advisorLlmService = advisorLlmService;
        this.semanticSearchService = semanticSearchService;
        this.conversationService = conversationService;
        this.rateLimiter = rateLimiter;
        this.llmProvider = llmProvider;
        this.runtime = runtime;
        this.bookService = bookService;
        this.userService = userService;
        this.systemDocContext = systemDocContext;
    }

    public AiAdvisorResponse advise(UUID userId, AiAdvisorRequest request) {
        return advise(userId, request, null, null);
    }

    /**
     * Bản streaming: báo tiến độ qua {@code stage} (chuỗi tên giai đoạn) để controller
     * có thể đẩy sang SSE. Bản thân pipeline vẫn đồng bộ; giữ nguyên mọi đảm bảo
     * (R14: không bịa dữ liệu, fallback deterministic).
     *
     * <p>Cache: câu hỏi mới (không có conversationId/attachments) được cache kèm TTL 10
     * phút — lặp lại câu đã hỏi trả ngay, không tốn thêm lượt LLM. Cache hit vẫn phát đủ
     * stages để SSE hiển thị mạch lạc.
     */
    public AiAdvisorResponse advise(UUID userId, AiAdvisorRequest request, Consumer<String> stage) {
        return advise(userId, request, stage, null);
    }

    /**
     * Bản streaming đầy đủ: phát tiến độ qua {@code stage} và phát dần câu trả lời của
     * LLM qua {@code token} (chữ hiện dần trên UI). {@code token} chỉ là bản xem trước —
     * kết quả cuối vẫn là {@link AiAdvisorResponse} giàu đảm bảo trả về, phía client sẽ
     * ghi đè chữ đang stream bằng bản cuối (event {@code done}).
     */
    public AiAdvisorResponse advise(UUID userId, AiAdvisorRequest request,
                                    Consumer<String> stage, Consumer<String> token) {
        // Rate limit phải chạy TRƯỚC khi tra cache, không đặt trong adviseInternal. Nếu để
        // sau nhánh cache-hit thì một client spam lặp cùng một câu hỏi sẽ được miễn phí vô
        // hạn: cache hit trả sớm và không bao giờ tới bước đếm. Cache chỉ tiết kiệm lượt LLM,
        // còn hạn mức thì bảo vệ endpoint (docs/12 §6/§7) nên vẫn phải tính mọi request.
        rateLimiter.check(userId);

        String cacheKey = cacheKey(userId, request);
        if (cacheKey != null) {
            CacheEntry entry = responseCache.get(cacheKey);
            if (entry != null && entry.expiresAt() > System.currentTimeMillis()) {
                log.info("Advisor: cache hit user={} query={}", userId, request.query());
                emitStages(stage);
                return entry.response();
            }
        }
        AiAdvisorResponse response = adviseInternal(userId, request, stage, token);
        if (cacheKey != null && response != null) {
            responseCache.put(cacheKey, new CacheEntry(response, System.currentTimeMillis() + CACHE_TTL_MS));
            evictExpired();
        }
        return response;
    }

    private AiAdvisorResponse adviseInternal(UUID userId, AiAdvisorRequest request,
                                             Consumer<String> stage, Consumer<String> token) {
        long start = System.currentTimeMillis();

        String query = request.query().trim();
        int maxRecommendations = runtime.effectiveMaxRecommendations();
        //Lấy profile của người dùng đã đăng nhập
        UserContext userContext = resolveUserContext(userId);
        String attachmentText = buildAttachmentContext(request.attachments());
        //Các chính sách
        String policyContext = systemDocContext.advisorContext();
        // Ngữ cảnh đa lượt: ưu tiên lịch sử server (đã lưu qua conversationId); 
        // khách vãng lai / hội thoại server không truy cập được → dùng history client gửi kèm.
        List<String> history = resolveHistory(userId, request);
        log.info("Advisor bắt đầu: user={} queryLength={} attachments={} historyTurns={}", userId,
                query.length(), request.attachments() == null ? 0 : request.attachments().size(),
                history.size());

        boolean usedFallback = false;

        // 1. Tìm kiếm đúng với tên sách: gõ đúng tên sách → PostgreSQL lấy luôn tên đó làm tiêu chí
        // criteria rỗng, retrieval chạy bằng truy vấn thô.
        ExtractedCriteria titleHint = tryExactTitleCriteria(query);
        BookCriteria preCriteria = titleHint == null ? BookCriteria.empty() : titleHint.criteria();

  
//         Đi gom sách thật trong kho bằng 2 đường song song:
//       • Lên Qdrant tìm sách có ý nghĩa gần
//       giống câu hỏi.
//       • Xuống PostgreSQL tìm sách theo từ
//       khoá (bỏ mấy từ đệm như "tìm", "sách",
//       "cho").
//       -> Gộp 2 bên lại thành 1 rổ sách(candidates, tối đa 40 cuốn).
        emitStage(stage, "retrieval");
        HybridResult hybrid = retrieveHybrid(query, preCriteria, maxRecommendations,
                runtime.effectiveCandidateTopK());
        List<BookListResponse> candidates = new ArrayList<>(hybrid.candidates);
        boolean semanticFallback = hybrid.semanticFallback;
        if (semanticFallback) {
            usedFallback = true;
        }

        if (candidates.isEmpty()) {
            String keyword = dbKeyword(preCriteria, query);
            if (!keyword.isBlank()) {
                addUnique(candidates, browseTop(keyword, preCriteria, "relevance", maxRecommendations * 2));
            }
        }
        int candidateCount = candidates.size();
        log.info("Advisor: candidates={} retrievalFallback={}", candidateCount, semanticFallback);

        // 2b. Người dùng nêu ĐÚNG tên một cuốn sách (vd "Clean Code"): đưa cuốn khớp lên đầu
        // pool + ép vào kết quả cuối để semantic/topics không "dịch" truy vấn làm rớt cuốn đó.
        //RANKING_CANDIDATE_CAP = 8; lấy ra 8 cuốn đầu tiên
        PinMatch pin = pinExactTitle(candidates, query, preCriteria, maxRecommendations);
        candidates = pin.candidates();
        candidateCount = candidates.size();

        // 3. MỘT lượt LLM: phân loại intent + trích tiêu chí + xếp hạng candidates + message.
        emitStage(stage, "ranking");
        List<BookListResponse> rankingCandidates =
                candidates.size() > RANKING_CANDIDATE_CAP ? candidates.subList(0, RANKING_CANDIDATE_CAP) : candidates;
        AdvisorLlmService.AdvisorOutcome outcome;
        try {
            outcome = advisorLlmService.advisor(
                    query, rankingCandidates, maxRecommendations, history, userContext, attachmentText,
                    policyContext, token);
        } catch (LlmException ex) {
            log.warn("Advisor: LLM gộp lỗi, fallback deterministic: {}", ex.getMessage());
            if (candidates.isEmpty()) {
                return finish(userId, request.conversationId(), query, AiIntents.BOOK_SEARCH, null,
                        List.of(), AiPromptTemplates.ASK_FOR_MORE_MESSAGE, true,
                        "ADVISOR_LLM_FAILED", 0, start, attachmentText);
            }
            List<AiRecommendation> recommendations =
                    RecommendationValidator.topCandidates(filterBooks(candidates, preCriteria), maxRecommendations);
            return finish(userId, request.conversationId(), query, AiIntents.BOOK_SEARCH, preCriteria,
                    ground(recommendations), AiPromptTemplates.LLM_FALLBACK_MESSAGE, true,
                    "ADVISOR_LLM_FAILED", candidateCount, start, attachmentText);
        }

        BookCriteria criteria = titleHint != null ? titleHint.criteria() : outcome.criteria();
        String intent = outcome.intent();

        if (criteria == null || criteria.isEmpty()) {
            // Lưới an toàn: đòi thông tin riêng tư (mật khẩu/OTP/thẻ/thông tin người khác...)
            // luôn bị từ chối deterministic kể cả khi model chệch hướng (docs/08 §10).
            if (PrivateQueryGuard.isPrivate(query) && !PrivateQueryGuard.isExplicitSearch(query)) {
                log.info("Advisor: chặn câu hỏi riêng tư (PRIVACY_GUARD)");
                return finish(userId, request.conversationId(), query, AiIntents.CHAT_OTHER, null,
                        List.of(), PrivateQueryGuard.refusalMessage(), false, null, 0, start, attachmentText);
            }
            // CHAT_OTHER ("bạn là ai?", chào hỏi, phiếm, hỏi thông tin tài khoản, định nghĩa...)
            if (AiIntents.CHAT_OTHER.equals(intent)) {
                log.info("Advisor: hội thoại (CHAT_OTHER)");
                return finish(userId, request.conversationId(), query, AiIntents.CHAT_OTHER, null,
                        List.of(), messageOr(outcome.message(), AiPromptTemplates.PERSONA_INTRO_MESSAGE),
                        false, null, 0, start, attachmentText);
            }
            log.info("Advisor: thiếu tiêu chí hoặc câu hỏi chung, gửi message phản hồi");
            return finish(userId, request.conversationId(), query, intent, null,
                    List.of(), messageOr(outcome.message(), AiPromptTemplates.ASK_FOR_MORE_MESSAGE),
                    false, null, 0, start, attachmentText);
        }

        int effectiveMax = (criteria.limit() != null && criteria.limit() > 0)
                ? Math.min(criteria.limit(), maxRecommendations)
                : maxRecommendations;

        // 3a. Câu CHỈ có ràng buộc (giá/đánh giá/tồn kho), không có tín hiệu chủ đề → LLM không
        // thể xếp hạng theo độ liên quan. Browse deterministic toàn bộ theo ràng buộc, không
        // đánh dấu fallback (đây là đường chính, không phải lưới an toàn).
        if (!hasTextSignal(criteria)) {
            List<BookListResponse> browse = browseByCriteria(criteria, effectiveMax * 4, effectiveMax * 2);
            if (browse.isEmpty()) {
                return finish(userId, request.conversationId(), query, intent, criteria,
                        List.of(), GroundedMessage.noResult(), false, null, 0, start, attachmentText);
            }
            List<AiRecommendation> recommendations =
                    RecommendationValidator.topCandidates(browse, effectiveMax);
            return finish(userId, request.conversationId(), query, intent, criteria,
                    ground(recommendations), GroundedMessage.advice(intent, recommendations), false,
                    null, browse.size(), start, attachmentText);
        }

        // 3b. Retrieval không có candidates nhưng LLM trích được tiêu chí → bù bằng browse
        // theo chính tiêu chí đó (deterministic), tránh sót kết quả với câu chỉ có điều kiện.
        if (candidates.isEmpty()) {
            List<BookListResponse> supplement = browseByCriteria(criteria, effectiveMax * 4, effectiveMax * 2);
            if (supplement.isEmpty()) {
                return finish(userId, request.conversationId(), query, intent, criteria,
                        List.of(), GroundedMessage.noResult(), true, "RETRIEVAL_FALLBACK", 0, start, attachmentText);
            }
            List<AiRecommendation> recommendations =
                    RecommendationValidator.topCandidates(supplement, effectiveMax);
            return finish(userId, request.conversationId(), query, intent, criteria,
                    ground(recommendations), GroundedMessage.advice(intent, recommendations), true,
                    "RETRIEVAL_FALLBACK", supplement.size(), start, attachmentText);
        }

        // 4. Validate chống hallucination: chỉ giữ bookId có thật trong candidates.
        List<AiRecommendation> recommendations =
                RecommendationValidator.validate(outcome.rankedBooks(), candidates, effectiveMax);
        if (recommendations.isEmpty()) {
            log.warn("Advisor: toàn bộ bookId LLM trả không hợp lệ, dùng fallback");
            recommendations = RecommendationValidator.topCandidates(filterBooks(candidates, criteria), effectiveMax);
            return finish(userId, request.conversationId(), query, intent, criteria,
                    ground(recommendations), AiPromptTemplates.LLM_FALLBACK_MESSAGE, true,
                    "ALL_CANDIDATES_INVALID", candidateCount, start, attachmentText);
        }

        // 5. Post-filter theo tiêu chí (giá/trình độ/đánh giá/tồn kho). Toàn bộ bị loại → bù
        // bằng browse theo tiêu chí (deterministic), không trả sách vượt ngân sách.
        List<AiRecommendation> filtered = filterRecommendations(recommendations, criteria);
        if (filtered.isEmpty()) {
            List<BookListResponse> supplement = browseByCriteria(criteria, effectiveMax * 4, effectiveMax * 2);
            if (supplement.isEmpty()) {
                return finish(userId, request.conversationId(), query, intent, criteria,
                        List.of(), GroundedMessage.noResult(), usedFallback,
                        usedFallback ? "RETRIEVAL_FALLBACK" : null, candidateCount, start, attachmentText);
            }
            List<AiRecommendation> fallbackRecs =
                    RecommendationValidator.topCandidates(supplement, effectiveMax);
            fallbackRecs = guaranteePinned(fallbackRecs, pin.firstPinId(), candidates, effectiveMax);
            return finish(userId, request.conversationId(), query, intent, criteria,
                    ground(fallbackRecs), GroundedMessage.advice(intent, fallbackRecs), true,
                    "RETRIEVAL_FALLBACK", supplement.size(), start, attachmentText);
        }

        filtered = guaranteePinned(filtered, pin.firstPinId(), candidates, effectiveMax);
        String message = replyMessage(outcome.message(), intent, filtered);
        return finish(userId, request.conversationId(), query, intent, criteria,
                ground(filtered), message, usedFallback, usedFallback ? "RETRIEVAL_FALLBACK" : null,
                candidateCount, start, attachmentText);
    }

    /**
     * Lọc bớt gợi ý không thoả tiêu chí LLM trả về (giá/trình độ/đánh giá/tồn kho) — vì
     * retrieval gộp chạy trước khi có tiêu chí nên pool thô có thể chứa sách vượt ràng buộc.
     * Book thiếu dữ liệu (giá/điểm null) được giữ lại (không kết luận vi phạm).
     */
    private List<AiRecommendation> filterRecommendations(List<AiRecommendation> recommendations,
                                                         BookCriteria criteria) {
        if (criteria == null || criteria.isEmpty()) {
            return recommendations;
        }
        List<AiRecommendation> kept = new ArrayList<>(recommendations.size());
        for (AiRecommendation rec : recommendations) {
            if (rec != null && rec.book() != null && bookMatchesCriteria(rec.book(), criteria)) {
                kept.add(rec);
            }
        }
        return kept;
    }

    /** Lọc sách theo tiêu chí cho các nhánh fallback deterministic. */
    private List<BookListResponse> filterBooks(List<BookListResponse> books, BookCriteria criteria) {
        if (criteria == null || criteria.isEmpty() || books == null) {
            return books == null ? List.of() : books;
        }
        List<BookListResponse> kept = new ArrayList<>(books.size());
        for (BookListResponse book : books) {
            if (book != null && bookMatchesCriteria(book, criteria)) {
                kept.add(book);
            }
        }
        return kept;
    }

    private boolean bookMatchesCriteria(BookListResponse book, BookCriteria criteria) {
        if (criteria.maxPrice() != null && book.price() != null
                && book.price().compareTo(criteria.maxPrice()) > 0) {
            return false;
        }
        if (criteria.minPrice() != null && book.price() != null
                && book.price().compareTo(criteria.minPrice()) < 0) {
            return false;
        }
        if (criteria.level() != null && book.level() != null
                && book.level() != BookLevel.ALL_LEVELS && book.level() != criteria.level()) {
            return false;
        }
        if (criteria.minRating() != null
                && (book.ratingAvg() == null || book.ratingAvg().compareTo(criteria.minRating()) < 0)) {
            return false;
        }
        if (Boolean.TRUE.equals(criteria.inStockOnly()) && !book.inStock()) {
            return false;
        }
        return true;
    }

    /**
     * Bù candidates bằng PostgreSQL theo tiêu chí (dùng khi retrieval gộp không tìm thấy gì,
     * hoặc post-filter loại hết). Có topics/purposes/readers → FTS; chỉ có ràng buộc
     * (giá/đánh giá) → browse toàn bộ sắp theo rating. Không bao giờ làm chết pipeline.
     */
    private List<BookListResponse> browseByCriteria(BookCriteria criteria, int fetchSize, int resultSize) {
        try {
            String keyword = dbKeyword(criteria, null);
            PageResponse<BookListResponse> page = bookService.browse(new BookService.BrowseQuery(
                    keyword.isBlank() ? null : keyword,
                    null, null, null,
                    criteria.level() == null ? null : criteria.level().name(),
                    null, null,
                    criteria.minPrice(),
                    criteria.maxPrice(),
                    criteria.minRating(),
                    Boolean.TRUE.equals(criteria.inStockOnly()),
                    keyword.isBlank() ? "rating_desc" : "relevance", 1, fetchSize));
            List<BookListResponse> items = page.items();
            return items.size() > resultSize ? items.subList(0, resultSize) : items;
        } catch (Exception ex) {
            log.warn("Advisor: bù candidates theo tiêu chí lỗi, bỏ qua: {}", ex.getMessage());
            return List.of();
        }
    }

    /** Có tín hiệu chủ đề (topics/purposes/targetReaders) để xếp hạng theo độ liên quan? */
    private boolean hasTextSignal(BookCriteria criteria) {
        return !criteria.topics().isEmpty()
                || !criteria.purposes().isEmpty()
                || !criteria.targetReaders().isEmpty();
    }

    /** Lý do cho mỗi sách được sinh lại từ metadata thật, không dùng lý do LLM. */
    private List<AiRecommendation> ground(List<AiRecommendation> recommendations) {
        if (recommendations == null) {
            return List.of();
        }
        List<AiRecommendation> grounded = new ArrayList<>(recommendations.size());
        for (AiRecommendation r : recommendations) {
            if (r == null) {
                continue;
            }
            grounded.add(new AiRecommendation(r.book(), r.score(),
                    GroundedMessage.reasons(r.book())));
        }
        return grounded;
    }

    /**
     * Câu trả lời chính gửi khách: ưu tiên {@code message} mà LLM vừa viết ở bước xếp hạng
     * (giọng tư vấn tự nhiên, đổi theo từng câu hỏi — có thể phân tích so sánh, đi thẳng vào
     * nhu cầu). Rỗng/quá ngắn → rơi về template grounded cũ. Mọi con số hiển thị kèm vẫn do
     * cards + {@link #ground()} sinh từ dữ liệu thật.
     */
    private String replyMessage(String llmMessage, String intent, List<AiRecommendation> recommendations) {
        String text = llmMessage == null ? "" : llmMessage.trim();
        if (text.length() < MIN_LLM_MESSAGE_CHARS) {
            return GroundedMessage.advice(intent, recommendations);
        }
        if (text.length() > MAX_LLM_MESSAGE_CHARS) {
            int sentenceEnd = text.lastIndexOf('.', MAX_LLM_MESSAGE_CHARS);
            text = (sentenceEnd > MIN_LLM_MESSAGE_CHARS
                    ? text.substring(0, sentenceEnd + 1)
                    : text.substring(0, MAX_LLM_MESSAGE_CHARS)).strip();
        }
        return text;
    }

    private String messageOr(String message, String fallback) {
        if (message == null || message.isBlank()) {
            return fallback;
        }
        return message.trim();
    }

    /**
     * Ngữ cảnh đa lượt cho prompt: ưu tiên {@code recentTurns} từ server (nguồn sự thật,
     * không tin được client). Hội thoại server rỗng/không truy cập được (khách vãng lai
     * không lưu hội thoại, hoặc conversationId sai/chưa sync) → dùng {@code history}
     * client gửi kèm, đã được validation giới hạn số lượt và độ dài từng lượt.
     */
    private List<String> resolveHistory(UUID userId, AiAdvisorRequest request) {
        List<String> serverHistory = conversationService.recentTurns(
                userId, request.conversationId(), RECENT_TURNS);
        if (!serverHistory.isEmpty()) {
            return serverHistory;
        }
        List<AiAdvisorRequest.ChatTurn> clientHistory = request.history();
        if (clientHistory == null || clientHistory.isEmpty()) {
            return List.of();
        }
        List<String> context = new ArrayList<>(clientHistory.size());
        for (AiAdvisorRequest.ChatTurn turn : clientHistory) {
            if (turn == null || turn.content() == null || turn.content().isBlank()) {
                continue;
            }
            boolean assistant = "ASSISTANT".equalsIgnoreCase(turn.role());
            context.add((assistant ? "Trợ lý: " : "Người dùng: ") + turn.content().trim());
        }
        return context;
    }

    /** Hồ sơ người dùng đầy đủ cho AI cá nhân hoá: họ tên, email, sđt, vai trò, sở thích, kỹ năng, trình độ đọc. */
    private UserContext resolveUserContext(UUID userId) {
        if (userId == null) {
            return UserContext.empty();
        }
        try {
            var profile = userService.getProfile(userId);
            boolean isAdmin = profile.roles() != null && profile.roles().contains("ROLE_ADMIN");
            return new UserContext(
                    profile.fullName(),
                    profile.email(),
                    profile.phone(),
                    isAdmin,
                    profile.preferredCategories() != null ? profile.preferredCategories() : List.of(),
                    profile.interestedSkills() != null ? profile.interestedSkills() : List.of(),
                    profile.readingLevel(),
                    profile.bio()
            );
        } catch (Exception ex) {
            log.trace("Advisor: không đọc được hồ sơ user {}, dùng context rỗng: {}", userId, ex.getMessage());
            return new UserContext(null, null, null, false, List.of(), List.of(), null, null);
        }
    }

private void emitStage(Consumer<String> stage, String name) {
    if (stage == null) {
        return;
    }
    try {
        stage.accept(name);
    } catch (Exception ex) {
        log.trace("Advisor: bỏ qua lỗi khi báo tiến độ {}", name);
    }
}

    private SemanticSearchResponse retrieve(String semanticQuery, BookCriteria criteria, int topK) {
        SemanticSearchFilter filter = new SemanticSearchFilter(
                null,
                criteria.level(),
                criteria.minPrice(),
                criteria.maxPrice(),
                criteria.minRating(),
                criteria.inStockOnly());
        try {
            return semanticSearchService.search(new SemanticSearchRequest(semanticQuery, topK, filter));
        } catch (Exception ex) {
            log.warn("Advisor: retrieval lỗi hoàn toàn: {}", ex.getMessage());
            return new SemanticSearchResponse(List.of(), 0, true,
                    new SemanticSearchResponse.SearchInfo(llmProvider.provider(), llmProvider.model(),
                            0, topK, 0, 0, "RETRIEVAL_FAILED"));
        }
    }

    /** Kết quả retrieval hybrid: ứng viên đã dedup + cờ semantic có lỗi/fallback hay không. */
    private record HybridResult(List<BookListResponse> candidates, boolean semanticFallback) {
    }

    /**
     * Retrieval hybrid: PostgreSQL FTS (browse, dùng chính các tiêu chí trích xuất) là nguồn
     * đề xuất chính — "lấy thông tin đề xuất từ db" — còn Qdrant semantic mở rộng pool.
     * topics/purposes/targetReaders được đưa vào search_tsv (migration V23) nên câu hỏi theo
     * ý định ("cho sinh viên mới", "luyện phỏng vấn") khớp dữ liệu thật.
     */

    private HybridResult retrieveHybrid(String rawQuery, BookCriteria criteria, int max, int topK) {
        // Search trong Qdrant DB
        String semanticQuery = criteria.toSemanticQuery();
        if (semanticQuery.isBlank()) {
            semanticQuery = rawQuery;
        }
        SemanticSearchResponse semantic = retrieve(semanticQuery, criteria, topK);
        boolean semanticFallback = semantic.usedFallback();

        List<BookListResponse> merged = new ArrayList<>(semantic.results());

        // Search trong PostgreSQL DB: dbKeyword - orKeyword - browseTop
        String keyword = dbKeyword(criteria, rawQuery);
        if (!keyword.isBlank()) {
            addUnique(merged, browseTop(keyword, criteria, "relevance",
                    Math.min(Math.max(max * 3, 10), 30)));
        }

        // So sánh / nhiều chủ đề: bổ sung ứng viên riêng cho từng topic từ cả hai nguồn.
        if (criteria.topics() != null && criteria.topics().size() > 1) {
            for (String topic : criteria.topics()) {
                addUnique(merged, retrieve(topic, criteria, 3).results());
                addUnique(merged, browseTop(topic, criteria, "relevance", 3));
            }
        }
        // Gộp kết quả từ Qdrant và PostgreSQL vào danh sách merged, 
        // loại bỏ các sách trùng id và cắt tối đa 40 cuốn (poolCap).
        int poolCap = Math.max(topK * 4, 40);
        if (merged.size() > poolCap) {
            return new HybridResult(merged.subList(0, poolCap), semanticFallback);
        }
        return new HybridResult(merged, semanticFallback);
    }

    /**
     * Kết quả pin tên sách: candidates sau khi đưa cuốn khớp chính xác lên đầu pool,
     * kèm {@code firstPinId} (bookId cuốn đó, null nếu không khớp) để ép vào kết quả cuối.
     */
    private record PinMatch(List<BookListResponse> candidates, String firstPinId) {
    }

    /**
     * Đưa cuốn có tên khớp chính xác với truy vấn (bỏ dấu, chữ thường) lên đầu candidates.
     * Nếu chưa có trong pool thì truy vấn literal PostgreSQL bằng truy vấn gốc (đã lọc từ
     * khoá thừa) — phủ ca "tìm bằng đúng tên" mà semantic/topics bỏ sót. Không match → không đổi.
     */
    private PinMatch pinExactTitle(List<BookListResponse> candidates, String rawQuery,
                                   BookCriteria criteria, int max) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return new PinMatch(candidates, null);
        }
        String q = titleKey(rawQuery);
        if (q.length() < MIN_TITLE_KEY) {
            return new PinMatch(candidates, null);
        }
        List<BookListResponse> exact = new ArrayList<>();
        LinkedHashSet<String> pinnedIds = new LinkedHashSet<>();
        for (BookListResponse book : candidates) {
            if (book.id() != null && titleClose(titleKey(book.title()), q)
                    && pinnedIds.add(book.id().toString())) {
                exact.add(book);
            }
        }
        if (exact.isEmpty()) {
            // Level/trình độ thường do LLM ĐOÁN ra (query chỉ nói "java 21" không nói trình độ)
            // và filter level này từng loại bỏ đúng cuốn cần tìm (Java 21 là ADVANCED). Khi đã
            // có tên sách chính xác, truy vấn literal bỏ level để tên sách thắng tiêu chí suy diễn.
            BookCriteria probeCriteria = new BookCriteria(
                    criteria.topics(), null, criteria.purposes(), criteria.targetReaders(),
                    criteria.minPrice(), criteria.maxPrice(), criteria.minRating(),
                    criteria.limit(), criteria.inStockOnly());
            for (BookListResponse hit : browseTop(stripNoise(rawQuery), probeCriteria, "relevance",
                    Math.min(Math.max(max * 3, 10), 30))) {
                if (hit.id() != null && titleClose(titleKey(hit.title()), q)) {
                    pinnedIds.add(hit.id().toString());
                    exact.add(hit);
                }
            }
        }
        if (exact.isEmpty()) {
            return new PinMatch(candidates, null);
        }
        List<BookListResponse> merged = new ArrayList<>(exact);
        for (BookListResponse book : candidates) {
            if (book.id() != null && !pinnedIds.contains(book.id().toString())) {
                merged.add(book);
            }
        }
        return new PinMatch(merged, exact.get(0).id().toString());
    }

    /**
     * Ép cuốn khớp tên chính xác lên vị trí đầu của kết quả. Nếu LLM không chọn cuốn đó
     * trong rankedBooks thì deterministic đưa vào đầu (vẫn là sách thật từ PostgreSQL,
     * đã nằm trong candidates nên không vi phạm chống hallucination).
     */
    private List<AiRecommendation> guaranteePinned(List<AiRecommendation> recommendations,
                                                   String pinId,
                                                   List<BookListResponse> candidates,
                                                   int max) {
        if (pinId == null || recommendations == null) {
            return recommendations;
        }
        for (AiRecommendation rec : recommendations) {
            if (rec.book() != null && rec.book().id() != null && rec.book().id().toString().equals(pinId)) {
                List<AiRecommendation> out = new ArrayList<>();
                out.add(rec);
                for (AiRecommendation other : recommendations) {
                    if (other.book() == null || other.book().id() == null
                            || !other.book().id().toString().equals(pinId)) {
                        out.add(other);
                    }
                }
                return out.size() > max ? out.subList(0, max) : out;
            }
        }
        for (BookListResponse book : candidates) {
            if (book.id() != null && book.id().toString().equals(pinId)) {
                List<AiRecommendation> out = new ArrayList<>();
                out.add(new AiRecommendation(book, 1.0, GroundedMessage.reasons(book)));
                for (AiRecommendation rec : recommendations) {
                    if (rec.book() == null || rec.book().id() == null
                            || !rec.book().id().toString().equals(pinId)) {
                        out.add(rec);
                    }
                }
                return out.size() > max ? out.subList(0, max) : out;
            }
        }
        return recommendations;
    }

    /** Chuẩn hoá chuỗi so khớp: bỏ dấu tiếng Việt, chữ thường, gom khoảng trắng/dấu câu. */
    private static String titleKey(String s) {
        if (s == null) {
            return "";
        }
        String t = Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
        return t.replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** Tên sách (đã chuẩn hoá) có khớp truy vấn: bằng nhau / chứa nhau (tối thiểu MIN_TITLE_KEY ký tự)? */
    private boolean titleClose(String titleKey, String queryKey) {
        if (titleKey.isEmpty() || queryKey.isEmpty()) {
            return false;
        }
        if (titleKey.equals(queryKey)) {
            return true;
        }
        if (queryKey.length() >= MIN_TITLE_KEY && titleKey.contains(queryKey)) {
            return true;
        }
        return titleKey.length() >= MIN_TITLE_KEY && queryKey.contains(titleKey);
    }

    /** Lọc từ khoá thừa ("cuốn", "sách", "tìm"...), giữ lại đúng tên sách cho truy vấn literal. */
    private String stripNoise(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return Arrays.stream(titleKey(raw).split("\\s+"))
                .filter(word -> !TITLE_NOISE.contains(word))
                .collect(Collectors.joining(" "));
    }

    /**
     * Đường nhanh trích tiêu chí: người dùng gõ đúng tên cuốn sách ("java 21", "Clean Code")
     * thì chính tên khớp làm tiêu chí, bỏ hẳn call LLM trích tiêu chí 
     */
    private ExtractedCriteria tryExactTitleCriteria(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return null;
        }
        String q = titleKey(rawQuery);
        if (q.length() < MIN_TITLE_KEY) {
            return null;
        }
        try {
            for (BookListResponse hit : browseTop(stripNoise(rawQuery), BookCriteria.empty(), "relevance", 10)) {
                if (hit.title() != null && titleClose(titleKey(hit.title()), q)) {
                    BookCriteria criteria = new BookCriteria(
                            List.of(hit.title()), null, List.of(), List.of(),
                            null, null, null, null, null);
                    log.info("Advisor: fast-path tên sách chính xác '{}' -> topic '{}'",
                            rawQuery, hit.title());
                    return new ExtractedCriteria(AiIntents.BOOK_SEARCH, criteria, null);
                }
            }
        } catch (Exception ex) {
            log.trace("Advisor: fast-path tên sách bỏ qua: {}", ex.getMessage());
        }
        return null;
    }

    /**
     * Từ khoá FTS cho PostgreSQL: topics + purposes + targetReaders nối bằng {@code OR}
     * (websearch_to_tsquery hỗ trợ toán tử OR) để có pool đủ rộng cho LLM xếp hạng.
     *
     * <p>Khi chưa có tiêu chí (retrieval gộp chạy trước lượt LLM), câu hỏi thô được tách
     * thành các từ khoá có nghĩa nối {@code OR} — tránh websearch_to_tsquery hiểu khoảng
     * trắng là AND khiến câu tiếng Việt nhiều từ không khớp gì.
     */
    private String dbKeyword(BookCriteria criteria, String rawQuery) {
        LinkedHashSet<String> terms = new LinkedHashSet<>();
        terms.addAll(criteria.topics());
        terms.addAll(criteria.purposes());
        terms.addAll(criteria.targetReaders());
        if (terms.isEmpty()) {
            return orKeyword(rawQuery);
        }
        return String.join(" OR ", terms);
    }

    /** Tách câu thô thành từ khoá có nghĩa nối {@code OR} (bỏ hư từ ngắn), tối đa 8 từ. */
    private String orKeyword(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return "";
        }
        String normalized = Normalizer.normalize(rawQuery.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ', 'd');
        LinkedHashSet<String> terms = new LinkedHashSet<>();
        for (String word : normalized.split("[^\\p{L}\\p{N}]+")) {
            if (word.length() < 3 || QUERY_STOPWORDS.contains(word)) {
                continue;
            }
            terms.add(word);
            if (terms.size() >= 8) {
                break;
            }
        }
        return String.join(" OR ", terms);
    }

    /** Browse DB an toàn: lỗi SQL không được làm chết pipeline retrieval. */
    private List<BookListResponse> browseTop(String keyword, BookCriteria criteria, String sort, int size) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        try {
            PageResponse<BookListResponse> page = bookService.browse(new BookService.BrowseQuery(
                    keyword,
                    null, null, null,
                    criteria.level() == null ? null : criteria.level().name(),
                    null, null,
                    criteria.minPrice(),
                    criteria.maxPrice(),
                    criteria.minRating(),
                    Boolean.TRUE.equals(criteria.inStockOnly()),
                    sort, 1, size));
            return page.items();
        } catch (Exception ex) {
            log.warn("Advisor: DB browse retrieval lỗi, bỏ qua: {}", ex.getMessage());
            return List.of();
        }
    }

    private void addUnique(List<BookListResponse> target, List<BookListResponse> source) {
        if (source == null) {
            return;
        }
        for (BookListResponse candidate : source) {
            if (candidate == null) {
                continue;
            }
            boolean exists = target.stream().anyMatch(existing -> existing.id().equals(candidate.id()));
            if (!exists) {
                target.add(candidate);
            }
        }
    }

    /** Ghép nội dung ảnh/file đã trích xuất thành context cho LLM (giới hạn tổng độ dài). */
    private String buildAttachmentContext(List<AiAdvisorRequest.AttachmentPart> attachments) {
        if (attachments == null || attachments.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int total = 0;
        for (AiAdvisorRequest.AttachmentPart attachment : attachments) {
            if (attachment == null) {
                continue;
            }
            String content = attachment.content() == null ? "" : attachment.content().trim();
            if (content.isBlank()) {
                continue;
            }
            String label = attachment.name() == null ? "file đính kèm" : attachment.name();
            if (attachment.mimeType() != null && !attachment.mimeType().isBlank()) {
                label += " (" + attachment.mimeType() + ")";
            }
            if (total + content.length() > MAX_ATTACHMENT_CONTEXT_CHARS) {
                int room = MAX_ATTACHMENT_CONTEXT_CHARS - total;
                sb.append("• ").append(label).append(" (đã cắt):\n")
                        .append(content, 0, Math.max(room, 0)).append('\n');
                break;
            }
            sb.append("• ").append(label).append(":\n").append(content).append('\n');
            total += content.length();
        }
        return sb.toString();
    }

    private AiAdvisorResponse finish(UUID userId,
                                     UUID conversationId,
                                     String query,
                                     String intent,
                                     BookCriteria criteria,
                                     List<AiRecommendation> recommendations,
                                     String message,
                                     boolean usedFallback,
                                     String fallbackReason,
                                     int candidateCount,
                                     long start,
                                     String attachmentText) {
        // Snapshot lưu lên server để tái dựng lịch sử đầy đủ; meta để trống vì
        // conversationId chưa biết ở thời điểm lưu.
        AiAdvisorResponse snapshot = new AiAdvisorResponse(intent, criteria, recommendations,
                message, usedFallback, fallbackReason, null);
        UUID storedConversationId = null;
        // Khách vãng lai (userId == null): không lưu hội thoại server — ai_conversations
        // bắt buộc user_id (NOT NULL); lịch sử của khách do trình duyệt tự giữ (localStorage).
        if (userId != null) {
            try {
                storedConversationId = conversationService.recordAdvisorTurn(
                        userId, conversationId, query, snapshot, attachmentText);
            } catch (Exception ex) {
                log.warn("Advisor: không lưu được hội thoại: {}", ex.getMessage());
            }
        }
        long latency = System.currentTimeMillis() - start;
        log.info("Advisor kết thúc: recommendations={} usedFallback={} latencyMs={}",
                recommendations.size(), usedFallback, latency);
        AiAdvisorResponse.AdvisorMeta meta = new AiAdvisorResponse.AdvisorMeta(
                llmProvider.provider(), llmProvider.model(), candidateCount, latency, storedConversationId);
        return new AiAdvisorResponse(intent, criteria, recommendations, message,
                usedFallback, fallbackReason, meta);
    }
}
