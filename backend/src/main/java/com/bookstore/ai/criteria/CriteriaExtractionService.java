package com.bookstore.ai.criteria;

import com.bookstore.ai.context.UserContext;
import com.bookstore.ai.llm.LlmException;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.llm.LlmRequest;
import com.bookstore.ai.llm.LlmResult;
import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.book.BookRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Bước 3 pipeline advisor (docs/08 §4): câu tự nhiên → tiêu chí có cấu trúc.
 *
 * <p>Schema-constrained: gọi LLM ở JSON mode, parse rồi validate từng field
 * (level theo enum backend, giá không âm, minPrice &lt;= maxPrice). Malformed JSON được
 * retry 1 lần; vẫn lỗi thì ném {@link LlmException} để advisor fallback an toàn.
 */
@Service
public class CriteriaExtractionService {

    private static final Logger log = LoggerFactory.getLogger(CriteriaExtractionService.class);
    private static final int MAX_ATTEMPTS = 2;

    private final LlmProvider llmProvider;
    private final ObjectMapper objectMapper;
    private final BookRepository bookRepository;

    public CriteriaExtractionService(LlmProvider llmProvider, ObjectMapper objectMapper) {
        this(llmProvider, objectMapper, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public CriteriaExtractionService(LlmProvider llmProvider, ObjectMapper objectMapper,
                                     BookRepository bookRepository) {
        this.llmProvider = llmProvider;
        this.objectMapper = objectMapper;
        this.bookRepository = bookRepository;
    }

    /** Trích xuất tiêu chí (không kèm bối cảnh); ném {@link LlmException} khi provider/parse lỗi hết lượt retry. */
    public ExtractedCriteria extract(String query) {
        return extract(query, List.of(), null);
    }

    /** Trích xuất tiêu chí có kèm bối cảnh hội thoại để xử lý câu bổ sung (multi-turn). */
    public ExtractedCriteria extract(String query, List<String> history) {
        return extract(query, history, null);
    }

    /** Trích xuất tiêu chí có kèm bối cảnh hội thoại + hồ sơ người dùng (cá nhân hoá). */
    public ExtractedCriteria extract(String query, List<String> history, UserContext userContext) {
        return extract(query, history, userContext, null);
    }

    /** Trích xuất tiêu chí kèm cả nội dung ảnh/file đã trích xuất (đa phương thức). */
    public ExtractedCriteria extract(String query, List<String> history, UserContext userContext,
                                     String attachmentText) {
        LlmException last = null;
        String userProfile = userContext == null ? null : userContext.toProfileLine();
        Long activeBookCount = readActiveBookCount();
        String userPrompt = AiPromptTemplates.criteriaExtractionUser(
                query, history, userProfile, attachmentText, activeBookCount);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                LlmResult result = llmProvider.complete(new LlmRequest(
                        AiPromptTemplates.criteriaExtractionSystem(), userPrompt, true));
                return parse(result.content());
            } catch (LlmException ex) {
                last = ex;
                log.warn("Trích xuất tiêu chí thất bại (lần {}): {}", attempt, ex.getMessage());
            }
        }
        throw last == null ? new LlmException("Không trích xuất được tiêu chí.") : last;
    }

    private Long readActiveBookCount() {
        if (bookRepository == null) {
            return null;
        }
        try {
            return bookRepository.countByActiveTrueAndDeletedFalse();
        } catch (Exception ex) {
            log.warn("Không đếm được sách khả dụng cho prompt AI: {}", ex.getMessage());
            return null;
        }
    }

    ExtractedCriteria parse(String content) {
        JsonNode root = readJson(content);
        if (root == null || !root.isObject()) {
            throw new LlmException("LLM không trả JSON tiêu chí hợp lệ.");
        }
        String intent = root.path("intent").asText("BOOK_SEARCH");
        String message = root.path("message").asText(AiPromptTemplates.ASK_FOR_MORE_MESSAGE);
        JsonNode criteriaNode = root.get("criteria");
        if (criteriaNode == null || criteriaNode.isNull() || !criteriaNode.isObject()) {
            return new ExtractedCriteria(intent, null, message);
        }
        Integer limit = criteriaNode.hasNonNull("limit") && criteriaNode.get("limit").isNumber()
                ? criteriaNode.get("limit").asInt() : null;
        Boolean inStockOnly = criteriaNode.hasNonNull("inStockOnly") && criteriaNode.get("inStockOnly").isBoolean()
                ? criteriaNode.get("inStockOnly").asBoolean() : null;

        BookCriteria criteria = new BookCriteria(
                readStringList(criteriaNode.get("topics")),
                BookCriteria.parseLevel(textOrNull(criteriaNode.get("level"))),
                readStringList(criteriaNode.get("purposes")),
                readStringList(criteriaNode.get("targetReaders")),
                readDecimal(criteriaNode.get("minPrice")),
                readDecimal(criteriaNode.get("maxPrice")),
                readDecimal(criteriaNode.get("minRating")),
                limit,
                inStockOnly);
        return new ExtractedCriteria(intent, criteria.isEmpty() ? null : criteria, message);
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

    private List<String> readStringList(JsonNode node) {
        if (node == null || !node.isArray()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : node) {
            if (item != null && item.isTextual() && !item.asText().isBlank()) {
                values.add(item.asText().trim());
            }
        }
        return values;
    }

    private String textOrNull(JsonNode node) {
        return node != null && node.isTextual() && !node.asText().isBlank() ? node.asText().trim() : null;
    }

    private BigDecimal readDecimal(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            if (node.isNumber()) {
                return node.decimalValue();
            }
            if (node.isTextual() && !node.asText().isBlank()) {
                return new BigDecimal(node.asText().trim());
            }
        } catch (NumberFormatException ex) {
            return null;
        }
        return null;
    }
}
