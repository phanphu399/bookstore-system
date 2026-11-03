package com.bookstore.ai.advisor;

import com.bookstore.ai.criteria.BookCriteria;
import com.bookstore.ai.llm.LlmException;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.llm.LlmRequest;
import com.bookstore.ai.llm.LlmResult;
import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.book.dto.BookListResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bước 6 pipeline advisor (docs/08 §4): LLM xếp hạng/giải thích trong danh sách
 * candidates cho trước. Kết quả chưa đáng tin — luôn đi qua {@link RecommendationValidator}.
 */
@Service
public class RecommendationRankingService {

    private static final Logger log = LoggerFactory.getLogger(RecommendationRankingService.class);
    private static final int MAX_ATTEMPTS = 2;

    private final LlmProvider llmProvider;
    private final ObjectMapper objectMapper;

    public RecommendationRankingService(LlmProvider llmProvider, ObjectMapper objectMapper) {
        this.llmProvider = llmProvider;
        this.objectMapper = objectMapper;
    }

    public RankingResult rank(BookCriteria criteria, List<BookListResponse> candidates, int max) {
        return rank(criteria, candidates, max, null, List.of(), null);
    }

    public RankingResult rank(BookCriteria criteria, List<BookListResponse> candidates, int max,
                              String query, List<String> history, com.bookstore.ai.context.UserContext userContext) {
        String candidatesJson = serializeCandidates(candidates);
        String system = AiPromptTemplates.rankingSystem(max);
        String userProfile = userContext == null ? null : userContext.toProfileLine();
        String user = AiPromptTemplates.rankingUser(query, criteria, candidatesJson, history, userProfile);
        LlmException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                LlmResult result = llmProvider.complete(new LlmRequest(system, user, true));
                return parse(result.content());
            } catch (LlmException ex) {
                last = ex;
                log.warn("Xếp hạng bằng LLM thất bại (lần {}): {}", attempt, ex.getMessage());
            }
        }
        throw last == null ? new LlmException("Không xếp hạng được candidates.") : last;
    }

    RankingResult parse(String content) {
        JsonNode root = readJson(content);
        if (root == null || !root.isObject()) {
            throw new LlmException("LLM không trả JSON xếp hạng hợp lệ.");
        }
        String message = root.path("message").asText("");
        List<RankingResult.RankedBook> books = new ArrayList<>();
        JsonNode ranked = root.get("rankedBooks");
        if (ranked != null && ranked.isArray()) {
            // Giữ dấu vết khi bookId bị model bịa/đổi format → advisor lọc hết → fallback.
            log.info("Ranking LLM trả {} mục; raw: {}", ranked.size(),
                    content.length() > 700 ? content.substring(0, 700) + "..." : content);
            for (JsonNode item : ranked) {
                if (item == null || !item.isObject()) {
                    continue;
                }
                String bookId = item.path("bookId").asText(null);
                Double score = item.hasNonNull("score") && item.get("score").isNumber()
                        ? item.get("score").asDouble() : null;
                List<String> reasons = new ArrayList<>();
                JsonNode reasonsNode = item.get("reasons");
                if (reasonsNode != null && reasonsNode.isArray()) {
                    for (JsonNode reason : reasonsNode) {
                        if (reason != null && reason.isTextual()) {
                            reasons.add(reason.asText());
                        }
                    }
                }
                books.add(new RankingResult.RankedBook(bookId, score, reasons));
            }
        }
        if (books.isEmpty()) {
            // Candidates có dữ liệu (advisor chỉ gọi rank khi có) mà model trả rỗng/ toàn id
            // sai → coi như lỗi parse để rank() thử lại lần nữa; hết lượt → fallback deterministic.
            throw new LlmException("LLM trả rankedBooks rỗng hoặc toàn bookId không khớp candidates.");
        }
        return new RankingResult(message, books);
    }

    private JsonNode readJson(String content) {
        if (content == null) {
            return null;
        }
        String cleaned = content.trim();
        if (cleaned.startsWith("```")) {
            int firstLineBreak = cleaned.indexOf('\n');
            cleaned = firstLineBreak < 0 ? "" : cleaned.substring(firstLineBreak + 1);
            int fence = cleaned.lastIndexOf("```");
            if (fence >= 0) {
                cleaned = cleaned.substring(0, fence);
            }
        }
        int start = cleaned.indexOf('{');
        int end = cleaned.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        try {
            return objectMapper.readTree(cleaned.substring(start, end + 1));
        } catch (Exception ex) {
            return null;
        }
    }

    private String serializeCandidates(List<BookListResponse> candidates) {
        List<Map<String, Object>> payload = new ArrayList<>();
        for (BookListResponse book : candidates) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("bookId", book.id());
            item.put("title", book.title());
            item.put("level", book.level());
            item.put("price", book.price());
            item.put("inStock", book.inStock());
            item.put("quantity", book.quantity());
            item.put("publicationYear", book.publicationYear());
            item.put("ratingAvg", book.ratingAvg());
            item.put("category", book.category() == null ? null : book.category().name());
            item.put("author", book.author() == null ? null : book.author().name());
            if (book.topics() != null && !book.topics().isEmpty()) {
                item.put("topics", book.topics());
            }
            if (book.targetReaders() != null && !book.targetReaders().isEmpty()) {
                item.put("targetReaders", book.targetReaders());
            }
            payload.add(item);
        }
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new LlmException("Không serialize được candidates: " + ex.getMessage(), ex);
        }
    }
}
