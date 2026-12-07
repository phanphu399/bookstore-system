package com.bookstore.ai.advisor;

import com.bookstore.ai.context.UserContext;
import com.bookstore.ai.criteria.BookCriteria;
import com.bookstore.ai.llm.LlmException;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.llm.LlmRequest;
import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.book.BookRepository;
import com.bookstore.book.dto.BookListResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Lượt LLM GỘP của advisor (tối ưu độ trễ): một call duy nhất trả về
 * {@code intent + criteria + rankedBooks + message}, thay cho hai call tuần tự
 * (trích tiêu chí → xếp hạng) của pipeline cũ.
 *
 * <p>Vì retrieval chạy TRƯỚC bằng truy vấn thô, LLM nhận thẳng candidates trong cùng
 * prompt. Kết quả LLM (rankedBooks) vẫn KHÔNG đáng tin — luôn đi qua
 * {@link RecommendationValidator} và post-filter tiêu chí ở {@link AiAdvisorService}.
 *
 * <p>Schema-constrained + retry 1 lần khi parse lỗi. Candidates có dữ liệu mà model
 * trả rankedBooks rỗng → coi như lỗi parse để retry rồi mới fallback deterministic.
 */
@Service
public class AdvisorLlmService {

    private static final Logger log = LoggerFactory.getLogger(AdvisorLlmService.class);
    private static final int MAX_ATTEMPTS = 2;

    private final LlmProvider llmProvider;
    private final ObjectMapper objectMapper;
    private final BookRepository bookRepository;

    public AdvisorLlmService(LlmProvider llmProvider, ObjectMapper objectMapper) {
        this(llmProvider, objectMapper, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AdvisorLlmService(LlmProvider llmProvider, ObjectMapper objectMapper, BookRepository bookRepository) {
        this.llmProvider = llmProvider;
        this.objectMapper = objectMapper;
        this.bookRepository = bookRepository;
    }

    /**
     * Kết quả một lượt advisor: intent + tiêu chí đã validate + thứ tự candidates do LLM
     * chọn + message phản hồi. Tiêu chí có thể null (câu mơ hồ / hội thoại).
     */
    public record AdvisorOutcome(String intent, BookCriteria criteria,
                                 List<RankingResult.RankedBook> rankedBooks, String message) {
    }

    /**
     * Gọi LLM một lượt cho advisor. {@code candidates} đã được cắt bớt trước khi gọi.
     * Ném {@link LlmException} khi provider lỗi hết lượt retry hoặc JSON không hợp lệ.
     */
    public AdvisorOutcome advisor(String query, List<BookListResponse> candidates, int max,
                                  List<String> history, UserContext userContext, String attachmentText,
                                  String policyContext) {
        return advisor(query, candidates, max, history, userContext, attachmentText, policyContext, null);
    }

    /**
     * Bản streaming: như trên nhưng phát dần giá trị khoá {@code message} của JSON qua
     * {@code messageDelta} ngay khi model sinh ra (độ trễ cảm nhận thấp). Kết quả trả về
     * vẫn là outcome đã parse/validate đầy đủ — UI lấy bản cuối ở event {@code done} nên
     * chữ stream chỉ là bản xem trước.
     *
     * <p>Chỉ stream ở lần thử đầu; nếu lỗi, retry dùng {@link LlmProvider#complete} để
     * không phát trùng chữ.
     */
    public AdvisorOutcome advisor(String query, List<BookListResponse> candidates, int max,
                                  List<String> history, UserContext userContext, String attachmentText,
            String policyContext, Consumer<String> messageDelta) {
                                    // 8 quyển sách ->json 
        String candidatesJson = serializeCandidates(candidates);
        String system = AiPromptTemplates.advisorSystem(max);
        String userProfile = userContext == null ? null : userContext.toProfileLine();
        Long activeBookCount = readActiveBookCount();
        String user = AiPromptTemplates.advisorUser(
                query, candidatesJson, history, userProfile, attachmentText, activeBookCount, policyContext);
        LlmRequest request = new LlmRequest(system, user, true);

        boolean hasCandidates = candidates != null && !candidates.isEmpty();
        LlmException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                String content = messageDelta != null && attempt == 1
                        ? streamContent(request, messageDelta)
                        : llmProvider.complete(request).content();
                AdvisorOutcome outcome = parse(content);
                // CHAT_OTHER/BOOK_RAG hợp lệ dù rankedBooks rỗng; chỉ coi rỗng là lỗi khi
                // intent là tìm sách (BOOK_SEARCH/COMPARE/EXPLAIN) mà có candidates.
                if (hasCandidates && outcome.rankedBooks().isEmpty() && isSearchIntent(outcome.intent())) {
                    throw new LlmException("Advisor LLM trả rankedBooks rỗng dù có candidates.");
                }
                return outcome;
            } catch (LlmException ex) {
                last = ex;
                log.warn("Advisor LLM gộp thất bại (lần {}): {}", attempt, ex.getMessage());
            }
        }
        throw last == null ? new LlmException("Không nhận được kết quả advisor.") : last;
    }

    /** Gọi provider ở chế độ stream, gom nội dung và phát dần trường {@code message}. */
    private String streamContent(LlmRequest request, Consumer<String> messageDelta) {
        StringBuilder content = new StringBuilder();
        MessageJsonExtractor extractor = new MessageJsonExtractor(messageDelta);
        llmProvider.stream(request, chunk -> {
            if (chunk == null || chunk.isEmpty()) {
                return;
            }
            content.append(chunk);
            extractor.accept(content.toString());
        });
        return content.toString();
    }

    /**
     * Bóc dần giá trị của khoá {@code "message"} trong JSON đang stream về, để phát chữ
     * cho người dùng TRƯỚC khi JSON hoàn tất. Mỗi lần nhận buffer luỹ kế, giải mã lại
     * chuỗi message hiện có và chỉ phát phần MỚI (delta) — chịu được buffer còn dở dang
     * (chuỗi/escape Unicode bị cắt giữa chunk) và không parse toàn bộ JSON.
     */
    static final class MessageJsonExtractor {
        private final Consumer<String> onDelta;
        private int emitted = 0;

        MessageJsonExtractor(Consumer<String> onDelta) {
            this.onDelta = onDelta;
        }

        void accept(String buffer) {
            if (buffer == null || onDelta == null) {
                return;
            }
            String decoded = decodeMessageValue(buffer);
            if (decoded != null && decoded.length() > emitted) {
                onDelta.accept(decoded.substring(emitted));
                emitted = decoded.length();
            }
        }

        /** Tìm khoá "message" cấp object và giải mã giá trị chuỗi (có thể còn dở). null nếu chưa thấy. */
        private static String decodeMessageValue(String buffer) {
            int key = findMessageKey(buffer);
            if (key < 0) {
                return null;
            }
            int valueStart = key + "\"message\"".length();
            while (valueStart < buffer.length() && buffer.charAt(valueStart) != '"') {
                char c = buffer.charAt(valueStart);
                if (c == ':' || Character.isWhitespace(c)) {
                    valueStart++;
                } else {
                    return null; // giá trị không phải chuỗi (vd "message" nằm trong mảng)
                }
            }
            if (valueStart >= buffer.length()) {
                return null;
            }
            valueStart++; // bỏ dấu mở ngoặc kép
            StringBuilder out = new StringBuilder();
            for (int i = valueStart; i < buffer.length(); i++) {
                char c = buffer.charAt(i);
                if (c == '"') {
                    break; // hết chuỗi
                }
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                if (i + 1 >= buffer.length()) {
                    break; // escape chưa đủ, chờ chunk sau
                }
                char escaped = buffer.charAt(++i);
                switch (escaped) {
                    case '"' -> out.append('"');
                    case '\\' -> out.append('\\');
                    case '/' -> out.append('/');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    case 'u' -> {
                        if (i + 4 >= buffer.length()) {
                            return out.toString(); // escape Unicode chưa đủ 4 ký số
                        }
                        try {
                            out.append((char) Integer.parseInt(buffer.substring(i + 1, i + 5), 16));
                        } catch (NumberFormatException ex) {
                            return out.toString();
                        }
                        i += 4;
                    }
                    default -> out.append(escaped);
                }
            }
            return out.toString();
        }

        /** Vị trí khoá "message" ở cấp object (đứng sau '{' hoặc ',' và có dấu ':'). -1 nếu chưa có. */
        private static int findMessageKey(String buffer) {
            String needle = "\"message\"";
            for (int from = 0; ; ) {
                int idx = buffer.indexOf(needle, from);
                if (idx < 0) {
                    return -1;
                }
                int p = idx - 1;
                while (p >= 0 && Character.isWhitespace(buffer.charAt(p))) {
                    p--;
                }
                boolean objectLevel = p >= 0 && (buffer.charAt(p) == '{' || buffer.charAt(p) == ',');
                int c = idx + needle.length();
                while (c < buffer.length() && Character.isWhitespace(buffer.charAt(c))) {
                    c++;
                }
                if (objectLevel && c >= buffer.length()) {
                    return -1; // khoá đúng nhưng dấu ':' chưa tới (chờ chunk sau)
                }
                if (objectLevel && buffer.charAt(c) == ':') {
                    return idx;
                }
                from = idx + needle.length();
            }
        }
    }

    private boolean isSearchIntent(String intent) {
        return "BOOK_SEARCH".equals(intent) || "BOOK_COMPARE".equals(intent) || "BOOK_EXPLAIN".equals(intent);
    }

    AdvisorOutcome parse(String content) {
        JsonNode root = readJson(content);
        if (root == null || !root.isObject()) {
            throw new LlmException("LLM không trả JSON advisor hợp lệ.");
        }
        String intent = root.path("intent").asText("BOOK_SEARCH");
        String message = root.path("message").asText(AiPromptTemplates.ASK_FOR_MORE_MESSAGE);
        BookCriteria criteria = parseCriteria(root.get("criteria"));
        List<RankingResult.RankedBook> rankedBooks = parseRankedBooks(root.get("rankedBooks"));
        return new AdvisorOutcome(intent, criteria, rankedBooks, message);
    }

    private BookCriteria parseCriteria(JsonNode criteriaNode) {
        if (criteriaNode == null || criteriaNode.isNull() || !criteriaNode.isObject()) {
            return null;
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
        return criteria.isEmpty() ? null : criteria;
    }

    private List<RankingResult.RankedBook> parseRankedBooks(JsonNode ranked) {
        List<RankingResult.RankedBook> books = new ArrayList<>();
        if (ranked == null || !ranked.isArray()) {
            return books;
        }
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
        return books;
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

    private String serializeCandidates(List<BookListResponse> candidates) {
        List<Map<String, Object>> payload = new ArrayList<>();
        if (candidates != null) {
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
        }
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new LlmException("Không serialize được candidates: " + ex.getMessage(), ex);
        }
    }
}
