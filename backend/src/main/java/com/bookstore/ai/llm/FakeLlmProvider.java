package com.bookstore.ai.llm;

import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.ai.safety.PrivateQueryGuard;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * LLM giả lập — deterministic, không gọi mạng (docs/08 §1.4, docs/13).
 *
 * <p>Dùng cho dev/test để bộ test không phụ thuộc OpenAI. Sinh JSON đúng schema cho hai
 * tác vụ của advisor bằng luật từ khoá tiếng Việt; không mang "trí tuệ" thật nhưng đủ để
 * kiểm chứng pipeline, validation và guard chống bịa.
 */
@Component
@ConditionalOnProperty(name = "ai.llm.provider", havingValue = "fake", matchIfMissing = true)
public class FakeLlmProvider implements LlmProvider {

    private static final Pattern NUMBER = Pattern.compile(
            "(\\d+(?:[.,]\\d+)?)\\s*(trieu|tr|k|nghin|ngan)?");

    private static final Pattern PRICE_IN_BOOK_LINE = Pattern.compile(
            "Giá:\\s*([0-9.,]+)\\s*đ");

    private static final Map<String, String> TOPICS = new LinkedHashMap<>();
    private static final Map<String, String> LEVELS = new LinkedHashMap<>();
    private static final Map<String, String> PURPOSES = new LinkedHashMap<>();
    private static final Map<String, String> READERS = new LinkedHashMap<>();

    static {
        TOPICS.put("machine learning", "Machine Learning");
        TOPICS.put("hoc may", "Machine Learning");
        TOPICS.put("javascript", "JavaScript");
        TOPICS.put("java", "Java");
        TOPICS.put("python", "Python");
        TOPICS.put("react", "Web Development");
        TOPICS.put("frontend", "Web Development");
        TOPICS.put("backend", "Web Development");
        TOPICS.put("web", "Web Development");
        TOPICS.put("sql", "Database");
        TOPICS.put("co so du lieu", "Database");
        TOPICS.put("database", "Database");
        TOPICS.put("thuat toan", "Algorithms");
        TOPICS.put("cau truc du lieu", "Algorithms");
        TOPICS.put("algorithm", "Algorithms");
        TOPICS.put("clean code", "Clean Code");
        TOPICS.put("design pattern", "Software Architecture");
        TOPICS.put("kien truc", "Software Architecture");
        TOPICS.put("spring boot", "Spring Boot");
        TOPICS.put("spring", "Spring Boot");
        TOPICS.put("microservices", "Microservices");
        TOPICS.put("tri tue nhan tao", "Artificial Intelligence");
        TOPICS.put("sach ai", "Artificial Intelligence");
        TOPICS.put("lap trinh ai", "Artificial Intelligence");
        TOPICS.put("deep learning", "Artificial Intelligence");
        TOPICS.put("hoc sau", "Artificial Intelligence");
        TOPICS.put("artificial intelligence", "Artificial Intelligence");
        TOPICS.put("nlp", "Natural Language Processing");
        TOPICS.put("xu ly ngon ngu tu nhien", "Natural Language Processing");
        TOPICS.put("rag", "RAG");
        TOPICS.put("cloud", "Cloud Computing");
        TOPICS.put("dien toan dam may", "Cloud Computing");
        TOPICS.put("an toan thong tin", "Cybersecurity");
        TOPICS.put("bao mat", "Cybersecurity");
        TOPICS.put("cybersecurity", "Cybersecurity");
        TOPICS.put("docker", "DevOps");
        TOPICS.put("kubernetes", "DevOps");
        TOPICS.put("devops", "DevOps");
        TOPICS.put("tai chinh", "Finance");
        TOPICS.put("finance", "Finance");
        TOPICS.put("marketing", "Business");
        TOPICS.put("kinh doanh", "Business");
        TOPICS.put("kinh te", "Economics");
        TOPICS.put("kinh te vi mo", "Economics");
        TOPICS.put("kinh te vi mo", "Economics");
        TOPICS.put("khoi nghiep", "Startup");
        TOPICS.put("dau tu", "Investment");
        TOPICS.put("chung khoan", "Investment");
        TOPICS.put("tam ly", "Psychology");
        TOPICS.put("psychology", "Psychology");
        TOPICS.put("ky nang", "Self Development");
        TOPICS.put("phat trien ban than", "Self Development");
        TOPICS.put("tieng anh", "English Learning");
        TOPICS.put("ielts", "English Learning");
        TOPICS.put("toeic", "English Learning");
        TOPICS.put("ngoai ngu", "English Learning");
        TOPICS.put("lich su", "History");
        TOPICS.put("su viet nam", "History");
        TOPICS.put("suc khoe", "Health");
        TOPICS.put("dinh duong", "Health");
        TOPICS.put("y hoc", "Health");
        TOPICS.put("phap luat", "Law");
        TOPICS.put("luat", "Law");
        TOPICS.put("van hoc", "Literature");
        TOPICS.put("khoa hoc", "Science");
        TOPICS.put("dac nhan tam", "Đắc nhân tâm");
        TOPICS.put("nha gia kim", "Nhà giả kim");
        TOPICS.put("toi thay hoa vang", "Tôi thấy hoa vàng trên cỏ xanh");
        TOPICS.put("tren duong bang", "Trên đường băng");
        TOPICS.put("tuoi tre dang gia bao nhieu", "Tuổi trẻ đáng giá bao nhiêu");
        TOPICS.put("ca phe cung tony", "Cà phê cùng Tony");

        LEVELS.put("nguoi moi", "BEGINNER");
        LEVELS.put("moi bat dau", "BEGINNER");
        LEVELS.put("moi hoc", "BEGINNER");
        LEVELS.put("nhap mon", "BEGINNER");
        LEVELS.put("co ban", "BEGINNER");
        LEVELS.put("beginner", "BEGINNER");
        LEVELS.put("bat dau", "BEGINNER");
        LEVELS.put("nang cao", "ADVANCED");
        LEVELS.put("chuyen sau", "ADVANCED");
        LEVELS.put("chuyen gia", "ADVANCED");
        LEVELS.put("advanced", "ADVANCED");
        LEVELS.put("expert", "ADVANCED");
        LEVELS.put("trung cap", "INTERMEDIATE");
        LEVELS.put("intermediate", "INTERMEDIATE");

        PURPOSES.put("phong van", "Interview Preparation");
        PURPOSES.put("interview", "Interview Preparation");
        PURPOSES.put("on thi", "Exam Preparation");
        PURPOSES.put("hoc lap trinh", "Learn Programming");
        PURPOSES.put("learn programming", "Learn Programming");
        PURPOSES.put("nang cao ky nang", "Improve Skills");
        PURPOSES.put("improve skills", "Improve Skills");
        PURPOSES.put("khoi nghiep", "Startup");
        PURPOSES.put("startup", "Startup");
        PURPOSES.put("quan ly", "Management");
        PURPOSES.put("management", "Management");

        READERS.put("sinh vien", "Student");
        READERS.put("student", "Student");
        READERS.put("nguoi di lam", "Professional");
        READERS.put("developer", "Professional");
        READERS.put("dev", "Professional");
        READERS.put("ky su", "Professional");
        READERS.put("tre em", "Children");
        READERS.put("thieu nhi", "Children");
        READERS.put("phu huynh", "Parent");
    }

    private static final String CHAT_HELLO_MESSAGE =
            "Xin chào %s! Tôi là SmartBook AI Shopping Assistant — trợ lý tư vấn sách của hiệu sách SmartBook. "
            + "Bạn muốn tìm cuốn sách nào hôm nay?";
    private static final String CHAT_THANKS_MESSAGE =
            "Rất vui được giúp bạn! Cần tư vấn sách thêm, bạn cứ nhắn tôi nhé.";
    private static final String CHAT_BYE_MESSAGE =
            "Tạm biệt bạn! Khi cần tư vấn sách, cứ quay lại nhé.";
    private static final String GENERAL_ANSWER_MESSAGE =
            "Tôi hiểu bạn đang hỏi một câu kiến thức chung. Trong phạm vi hiệu sách SmartBook, "
            + "tôi có thể giúp bạn tìm cuốn sách phù hợp để tìm hiểu vấn đề này — bạn muốn xem gợi ý không?";

    private final ObjectMapper objectMapper;

    public FakeLlmProvider(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String provider() {
        return "fake";
    }

    @Override
    public String model() {
        return "fake-rule-v1";
    }

    @Override
    public LlmResult complete(LlmRequest request) {
        String system = request.systemPrompt() == null ? "" : request.systemPrompt();
        if (system.contains(AiPromptTemplates.TASK_ANALYZE)) {
            return new LlmResult(request.hasImages()
                    ? "Không thể phân tích nội dung ảnh ở chế độ giả lập (AI_LLM_PROVIDER=fake). "
                    + "Vui lòng bật AI_LLM_PROVIDER=openai để sử dụng model thị giác (vision)."
                    : "");
        }
        if (system.contains(AiPromptTemplates.TASK_ADVISOR)) {
            return new LlmResult(advisor(request.userPrompt()));
        }
        if (system.contains(AiPromptTemplates.TASK_EXTRACT)) {
            return new LlmResult(extract(request.userPrompt()));
        }
        if (system.contains(AiPromptTemplates.TASK_RANK)) {
            return new LlmResult(rank(request.userPrompt()));
        }
        if (system.contains(AiPromptTemplates.TASK_RAG)) {
            return new LlmResult(ragAnswer(request.userPrompt()));
        }
        return new LlmResult("{}");
    }

    // ------------------------------------------------------ criteria extraction

    private String extract(String userPrompt) {
        String query = userPrompt == null ? "" : userPrompt;
        int marker = query.indexOf(AiPromptTemplates.CURRENT_QUERY_MARKER);
        if (marker >= 0) {
            query = query.substring(marker + AiPromptTemplates.CURRENT_QUERY_MARKER.length()).trim();
        }
        int factsMarker = query.indexOf(AiPromptTemplates.CATALOG_FACTS_MARKER);
        if (factsMarker >= 0) {
            query = query.substring(0, factsMarker).trim();
        }
        String userName = readUserName(userPrompt);
        String normalized = normalize(query);

        List<String> topics = matchAll(normalized, TOPICS);
        String level = matchFirst(normalized, LEVELS);
        List<String> purposes = matchAll(normalized, PURPOSES);
        List<String> readers = matchAll(normalized, READERS);
        Budget budget = parseBudget(normalized);
        BigDecimal minRating = detectMinRating(normalized);
        Integer limit = parseRequestedLimit(normalized);
        Boolean inStockOnly = detectInStockOnly(normalized);

        boolean constraints = level != null || !purposes.isEmpty() || !readers.isEmpty()
                || budget.min() != null || budget.max() != null || minRating != null
                || limit != null || Boolean.TRUE.equals(inStockOnly);
        boolean searchVerb = hasSearchVerb(normalized);
        boolean definitional = isDefinitional(normalized);
        boolean comparison = isComparison(normalized);

        ObjectNode root = objectMapper.createObjectNode();

        // 0. Hỏi tiếp nối về sách trong lịch sử (Follow-up memory)
        if (isFollowUpBookQuestion(normalized) && userPrompt != null && userPrompt.contains("[Sách đã đề xuất trong lượt này:")) {
            String answer = answerFromHistoryRecommendations(normalized, userPrompt);
            if (answer != null) {
                root.put("intent", "CHAT_OTHER");
                root.putNull("criteria");
                root.put("message", answer);
                return root.toString();
            }
        }

        // 0.1 Hỏi về số lượng sách / kho sách của cửa hàng
        if (isCatalogCountQuestion(normalized) && userPrompt != null && userPrompt.contains(AiPromptTemplates.CATALOG_FACTS_MARKER)) {
            String fact = answerFromCatalogFacts(userPrompt);
            if (fact != null) {
                root.put("intent", "CHAT_OTHER");
                root.putNull("criteria");
                root.put("message", fact);
                return root.toString();
            }
        }

        // 1. So sánh sách → BOOK_COMPARE
        if (comparison && !topics.isEmpty()) {
            writeBookSearch(root, topics, level, purposes, readers, budget, minRating, limit, inStockOnly);
            root.put("intent", "BOOK_COMPARE");
            root.put("message", "Đã hiểu yêu cầu so sánh giữa các cuốn: " + String.join(", ", topics) + ".");
            return root.toString();
        }

        // 2. Hỏi NỘI DUNG bên trong sách → BOOK_RAG
        if (isBookContentQuestion(normalized)) {
            root.put("intent", "BOOK_RAG");
            root.putNull("criteria");
            root.put("message", AiPromptTemplates.RAG_REDIRECT_MESSAGE);
            return root.toString();
        }

        // 3. Đòi thông tin riêng tư nhạy cảm thật sự → từ chối, cùng chính sách backend.
        if (!searchVerb && !constraints && PrivateQueryGuard.isPrivate(query)) {
            root.put("intent", "CHAT_OTHER");
            root.putNull("criteria");
            root.put("message", PrivateQueryGuard.refusalMessage());
            return root.toString();
        }

        // 4. Có tín hiệu tìm sách (kể cả có chào hỏi kèm theo) → BOOK_SEARCH.
        if (constraints || searchVerb || (!topics.isEmpty() && !definitional)) {
            writeBookSearch(root, topics, level, purposes, readers, budget, minRating, limit, inStockOnly);
            return root.toString();
        }

        // 5. Chào hỏi/bản sắc/thông tin cá nhân của người dùng/cảm ơn/phiếm → CHAT_OTHER.
        if (isChatOnly(normalized)) {
            root.put("intent", "CHAT_OTHER");
            root.putNull("criteria");
            root.put("message", chatMessage(normalized, userName));
            return root.toString();
        }

        // 6. Câu hỏi kiến thức chung/định nghĩa ("Python là gì?", "vì sao trời mưa") → trả lời.
        if (definitional) {
            root.put("intent", "CHAT_OTHER");
            root.putNull("criteria");
            root.put("message", GENERAL_ANSWER_MESSAGE);
            return root.toString();
        }

        // 7. BOOK_SEARCH mơ hồ → hỏi thêm.
        root.put("intent", "BOOK_SEARCH");
        root.putNull("criteria");
        root.put("message", AiPromptTemplates.ASK_FOR_MORE_MESSAGE);
        return root.toString();
    }

    private String readUserName(String userPrompt) {
        if (userPrompt == null || !userPrompt.contains(AiPromptTemplates.USER_PROFILE_MARKER)) {
            return null;
        }
        int start = userPrompt.indexOf(AiPromptTemplates.USER_PROFILE_MARKER)
                + AiPromptTemplates.USER_PROFILE_MARKER.length();
        int end = userPrompt.indexOf('\n', start);
        String line = end < 0 ? userPrompt.substring(start) : userPrompt.substring(start, end);
        int nameMarker = line.indexOf("Tên: ");
        if (nameMarker < 0) {
            return null;
        }
        String name = line.substring(nameMarker + "Tên: ".length());
        int roleMarker = name.indexOf(',');
        if (roleMarker >= 0) {
            name = name.substring(0, roleMarker);
        }
        String trimmed = name.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean hasSearchVerb(String normalized) {
        return containsWordOr(normalized, List.of(
                "tim sach", "tim", "mua sach", "muon mua", "goi y", "de xuat", "muon doc",
                "muon hoc", "nen mua", "sach ve", "sach tu", "sach cho", "cuon sach ve",
                "tu van", "chon sach", "on thi", "phong van"));
    }

    private boolean isDefinitional(String normalized) {
        return containsWordOr(normalized, List.of(
                "la gi", "la the nao", "the nao la", "giai thich", "huong dan",
                "nghia la gi", "tai sao", "vi sao"));
    }

    private Integer parseRequestedLimit(String normalized) {
        Pattern pattern = Pattern.compile("(\\d+)\\s*(?:cuon|quyen|dau sach|sach)");
        Matcher matcher = pattern.matcher(normalized);
        if (matcher.find()) {
            try {
                int count = Integer.parseInt(matcher.group(1));
                if (count > 0 && count <= 20) {
                    return count;
                }
            } catch (Exception ex) {
                // ignore
            }
        }
        if (containsWordOr(normalized, List.of("1 cuon", "mot cuon", "cuon duy nhat", "1 quyen", "mot quyen"))) {
            return 1;
        }
        if (containsWordOr(normalized, List.of("2 cuon", "hai cuon", "2 quyen", "hai quyen"))) {
            return 2;
        }
        if (containsWordOr(normalized, List.of("3 cuon", "ba cuon", "3 quyen", "ba quyen"))) {
            return 3;
        }
        return null;
    }

    private Boolean detectInStockOnly(String normalized) {
        if (containsWordOr(normalized, List.of("con hang", "san co", "mua ngay", "mua duoc ngay", "giao ngay"))) {
            return true;
        }
        return null;
    }

    private boolean isCatalogCountQuestion(String normalized) {
        return containsWordOr(normalized, List.of(
                "bao nhieu sach", "bao nhieu cuon", "bao nhieu dau sach", "tong so sach", "kho sach co"));
    }

    private String answerFromCatalogFacts(String userPrompt) {
        int idx = userPrompt.indexOf(AiPromptTemplates.CATALOG_FACTS_MARKER);
        if (idx < 0) {
            return null;
        }
        int start = idx + AiPromptTemplates.CATALOG_FACTS_MARKER.length();
        int end = userPrompt.indexOf('\n', start);
        String fact = end < 0 ? userPrompt.substring(start) : userPrompt.substring(start, end);
        return fact.trim();
    }

    private boolean isFollowUpBookQuestion(String normalized) {
        return containsWordOr(normalized, List.of(
                "cuon thu 2", "cuon thu 1", "cuon thu 3", "cuon thu hai", "cuon thu nhat", "cuon thu ba",
                "cuon dau tien", "cuon sau", "cuon truoc", "cuon vua roi", "cuon do",
                "trong cac cuon", "trong so cac cuon", "cuon nao re nhat", "cuon nao dat nhat",
                "gia bao nhieu", "bao nhieu tien", "tac gia la ai", "ai viet"));
    }

    private String answerFromHistoryRecommendations(String normalized, String userPrompt) {
        int startIdx = userPrompt.lastIndexOf("[Sách đã đề xuất trong lượt này:");
        if (startIdx < 0) return null;
        int endIdx = userPrompt.indexOf("]", startIdx);
        String block = endIdx > 0 ? userPrompt.substring(startIdx, endIdx) : userPrompt.substring(startIdx);
        List<String> bookLines = new ArrayList<>();
        Matcher bookMatcher = Pattern.compile("(\\d+\\.[^\\n\\]|]+)").matcher(block);
        while (bookMatcher.find()) {
            bookLines.add(bookMatcher.group(1).trim());
        }
        if (bookLines.isEmpty()) {
            String[] lines = block.split("\\r?\\n");
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.matches("^\\d+\\..*")) {
                    bookLines.add(trimmed);
                }
            }
        }
        if (bookLines.isEmpty()) return null;

        if (containsWordOr(normalized, List.of("cuon thu 2", "cuon thu hai", "cuon 2")) && bookLines.size() >= 2) {
            return "Về cuốn thứ 2 trong danh sách vừa gợi ý: " + bookLines.get(1) + ".";
        }
        if (containsWordOr(normalized, List.of("cuon thu 1", "cuon thu nhat", "cuon dau tien", "cuon 1"))) {
            return "Về cuốn đầu tiên trong danh sách vừa gợi ý: " + bookLines.get(0) + ".";
        }
        if (containsWordOr(normalized, List.of("cuon thu 3", "cuon thu ba", "cuon 3")) && bookLines.size() >= 3) {
            return "Về cuốn thứ 3 trong danh sách vừa gợi ý: " + bookLines.get(2) + ".";
        }
        if (containsWordOr(normalized, List.of("cuon nao re nhat", "re nhat", "gia re nhat"))) {
            String cheapest = cheapestBookLine(bookLines);
            if (cheapest != null) {
                return "Trong các cuốn vừa đề xuất trên, cuốn có giá thấp nhất là: " + cheapest + ".";
            }
            return "Trong các cuốn vừa đề xuất trên, dữ liệu chưa đủ giá để xác định cuốn rẻ nhất: " + bookLines.get(0) + ".";
        }
        return "Dựa trên danh sách các sách tôi vừa đề xuất cho bạn:\n" + String.join("\n", bookLines) + "\nBạn cần tìm hiểu kỹ hơn về cuốn nào trong số này?";
    }

    /** Trả về dòng sách có "Giá: ... đ" rẻ nhất trong danh sách, hoặc null nếu không sách nào có giá. */
    private String cheapestBookLine(List<String> bookLines) {
        String cheapest = null;
        BigDecimal minPrice = null;
        for (String line : bookLines) {
            Matcher matcher = PRICE_IN_BOOK_LINE.matcher(line);
            if (!matcher.find()) {
                continue;
            }
            try {
                BigDecimal price = new BigDecimal(matcher.group(1).replace(",", "").replace(".", ""));
                if (minPrice == null || price.compareTo(minPrice) < 0) {
                    minPrice = price;
                    cheapest = line;
                }
            } catch (NumberFormatException ex) {
                // Bỏ qua dòng không đọc được giá.
            }
        }
        return cheapest;
    }

    private void writeBookSearch(ObjectNode root, List<String> topics, String level,
                                 List<String> purposes, List<String> readers, Budget budget,
                                 BigDecimal minRating, Integer limit, Boolean inStockOnly) {
        root.put("intent", "BOOK_SEARCH");
        ObjectNode criteria = root.putObject("criteria");
        ArrayNode topicsNode = criteria.putArray("topics");
        topics.forEach(topicsNode::add);
        if (level == null) {
            criteria.putNull("level");
        } else {
            criteria.put("level", level);
        }
        ArrayNode purposesNode = criteria.putArray("purposes");
        purposes.forEach(purposesNode::add);
        ArrayNode readersNode = criteria.putArray("targetReaders");
        readers.forEach(readersNode::add);
        putDecimal(criteria, "minPrice", budget.min());
        putDecimal(criteria, "maxPrice", budget.max());
        putDecimal(criteria, "minRating", minRating);
        if (limit != null) {
            criteria.put("limit", limit);
        } else {
            criteria.putNull("limit");
        }
        if (inStockOnly != null) {
            criteria.put("inStockOnly", inStockOnly);
        } else {
            criteria.putNull("inStockOnly");
        }
        root.put("message", "Đã hiểu tiêu chí tìm sách của bạn.");
    }

    /** True khi câu đang nói chuyện phiếm/người dùng hỏi bản thân AI/hỏi danh tính cá nhân, KHÔNG yêu cầu tìm sách. */
    private boolean isChatOnly(String normalized) {
        if (thanks(normalized) || bye(normalized)) {
            return true;
        }
        return identity(normalized) || userIdentity(normalized) || greeting(normalized)
                || containsWordOr(normalized, List.of("may ngu", "do ngu", "lua dao", "no chuyen", "doc choi"));
    }

    private boolean isComparison(String normalized) {
        return containsWordOr(normalized, List.of(
                "so sanh", "khac nhau the nao", "khac gi", "nen mua cuon nao", "nen doc cuon nao", "lua chon giua"));
    }

    /** True khi câu hỏi về NỘI DUNG bên trong một cuốn sách. */
    private boolean isBookContentQuestion(String normalized) {
        return containsWordOr(normalized, List.of(
                "noi gi ve", "noi gi", "tom tat", "noi dung sach", "noi dung cuon", "chuong"));
    }

    private boolean identity(String normalized) {
        return containsWordOr(normalized, List.of(
                "ban la ai", "em la ai", "ai la ban", "ban la gi", "em la gi",
                "ban ten gi", "ten gi", "gioi thieu ban", "gioi thieu ve ban"));
    }

    private boolean userIdentity(String normalized) {
        return containsWordOr(normalized, List.of(
                "toi la ai", "toi ten gi", "ten toi la gi", "thong tin cua toi",
                "thong tin ca nhan", "tai khoan cua toi", "so thich cua toi",
                "email cua toi", "sdt cua toi", "so dien thoai cua toi", "biet toi khong", "toi thich gi",
                "t ten gi", "t la ai", "ten t la gi", "ten t", "t la gi", "t ten la gi",
                "minh ten gi", "minh la ai", "to ten gi", "to la ai", "biet t khong", "biet t la ai"));
    }

    private boolean greeting(String normalized) {
        return containsWordOr(normalized, List.of(
                "xin chao", "chao ban", "chao em", "chao", "hello", "hi", "alo"));
    }

    private boolean thanks(String normalized) {
        return containsWordOr(normalized, List.of("cam on", "thanks", "thank you"));
    }

    private boolean bye(String normalized) {
        return containsWordOr(normalized, List.of("tam biet", "bye", "hen gap lai"));
    }

    private boolean containsWordOr(String normalized, List<String> phrases) {
        for (String phrase : phrases) {
            if (containsWord(normalized, phrase)) {
                return true;
            }
        }
        return false;
    }

    private String chatMessage(String normalized, String userName) {
        if (userIdentity(normalized)) {
            String name = userName == null || userName.isBlank() ? "bạn" : userName;
            boolean onlyAskingName = containsWordOr(normalized, List.of("ten gi", "ten la gi", "ten toi", "ten t", "t ten"));
            if (onlyAskingName) {
                return "Bạn tên là " + name + " nhé! Hôm nay bạn cần tìm sách hay cần tôi tư vấn chủ đề gì?";
            }
            return "Bạn là " + name + ", khách hàng của NOVERA. Tôi có thông tin hồ sơ đọc sách của bạn trên hệ thống để tư vấn các cuốn sách phù hợp hơn!";
        }
        if (thanks(normalized)) {
            return CHAT_THANKS_MESSAGE;
        }
        if (bye(normalized)) {
            return CHAT_BYE_MESSAGE;
        }
        return CHAT_HELLO_MESSAGE.formatted(userName == null || userName.isBlank() ? "bạn" : userName);
    }

    private void putDecimal(ObjectNode node, String field, BigDecimal value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }

    private BigDecimal detectMinRating(String normalized) {
        if (normalized.contains("danh gia cao") || normalized.contains("rating cao")
                || normalized.contains("nhieu sao") || normalized.contains("4 sao")
                || normalized.contains("5 sao")) {
            return BigDecimal.valueOf(4);
        }
        return null;
    }

    private record Budget(BigDecimal min, BigDecimal max) {
    }

    private Budget parseBudget(String query) {
        List<Match> matches = new ArrayList<>();
        Matcher matcher = NUMBER.matcher(query);
        while (matcher.find()) {
            BigDecimal value = toAmount(matcher.group(1), matcher.group(2));
            if (value != null) {
                matches.add(new Match(matcher.start(), matcher.end(), value));
            }
        }
        if (matches.isEmpty()) {
            return new Budget(null, null);
        }
        if (matches.size() >= 2) {
            String between = query.substring(matches.get(0).end(), matches.get(1).start());
            if (between.contains("den") || between.contains("toi") || between.contains("-")
                    || between.contains("~")) {
                return ordered(matches.get(0).value(), matches.get(1).value());
            }
        }
        BigDecimal min = null;
        BigDecimal max = null;
        for (Match match : matches) {
            String before = query.substring(Math.max(0, match.start() - 14), match.start());
            if (before.contains("tren") || before.contains("lon hon") || before.contains(">")
                    || before.contains("it nhat") || before.contains("toi thieu")) {
                min = match.value();
            } else {
                max = match.value();
            }
        }
        return ordered(min, max);
    }

    private Budget ordered(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return new Budget(a, b);
        }
        return a.compareTo(b) <= 0 ? new Budget(a, b) : new Budget(b, a);
    }

    private BigDecimal toAmount(String number, String unit) {
        try {
            BigDecimal value = new BigDecimal(number.replace(',', '.'));
            if (unit == null) {
                return value;
            }
            return switch (unit) {
                case "trieu", "tr" -> value.multiply(BigDecimal.valueOf(1_000_000));
                default -> value.multiply(BigDecimal.valueOf(1_000));
            };
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private record Match(int start, int end, BigDecimal value) {
    }

    // ------------------------------------------------------ ranking

    private String rank(String userPrompt) {
        String prompt = userPrompt == null ? "" : userPrompt;
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode ranked = root.putArray("rankedBooks");
        JsonNode candidates = readCandidates(prompt);
        if (candidates == null || !candidates.isArray() || candidates.isEmpty()) {
            root.put("message", AiPromptTemplates.NO_CANDIDATES_MESSAGE);
            return root.toString();
        }

        String lowerPrompt = prompt.toLowerCase(Locale.ROOT);
        Integer limit = parseRequestedLimit(normalize(lowerPrompt));
        int max = limit != null && limit > 0 ? limit : 5;

        List<JsonNode> candidateList = new ArrayList<>();
        candidates.forEach(candidateList::add);

        // Sort candidates: ưu tiên khớp tiêu đề, danh mục, tác giả với chủ đề trong prompt
        candidateList.sort((a, b) -> {
            String titleA = a.path("title").asText("").toLowerCase(Locale.ROOT);
            String titleB = b.path("title").asText("").toLowerCase(Locale.ROOT);
            int scoreA = 0;
            int scoreB = 0;
            for (String kw : TOPICS.keySet()) {
                if (lowerPrompt.contains(kw)) {
                    if (titleA.contains(kw)) scoreA += 10;
                    if (titleB.contains(kw)) scoreB += 10;
                }
            }
            double ratingA = a.path("ratingAvg").asDouble(0.0);
            double ratingB = b.path("ratingAvg").asDouble(0.0);
            if (scoreA != scoreB) return Integer.compare(scoreB, scoreA);
            return Double.compare(ratingB, ratingA);
        });

        int count = 0;
        for (JsonNode candidate : candidateList) {
            if (count >= max) break;
            String bookId = candidate.path("bookId").asText(null);
            if (bookId == null || bookId.isBlank()) {
                continue;
            }
            ObjectNode entry = ranked.addObject();
            entry.put("bookId", bookId);
            // Không gán điểm "khớp %" giả: provider giả lập không thực sự phân tích
            // bởi AI → score = null, frontend hiển thị "Đề xuất AI" trung thực.
            entry.putNull("score");
            ArrayNode reasons = entry.putArray("reasons");
            // Lý do chỉ là metadata thật của sách (danh mục, tác giả, trình độ,
            // đánh giá, tồn kho) — không khẳng định mức độ "khớp" với tiêu chí.
            if (candidate.hasNonNull("category") && !candidate.get("category").asText().isBlank()) {
                reasons.add("Thuộc danh mục " + candidate.get("category").asText() + ".");
            } else {
                reasons.add("Sách hiện có trong kho SmartBook.");
            }
            if (candidate.hasNonNull("author") && !candidate.get("author").asText().isBlank()) {
                reasons.add("Tác giả: " + candidate.get("author").asText() + ".");
            }
            if (candidate.hasNonNull("level") && !"null".equalsIgnoreCase(candidate.get("level").asText())) {
                String lvl = candidate.get("level").asText();
                String lvlVi = "BEGINNER".equalsIgnoreCase(lvl) ? "Cơ bản" : "INTERMEDIATE".equalsIgnoreCase(lvl) ? "Trung cấp" : "Nâng cao";
                reasons.add("Trình độ: " + lvlVi + ".");
            }
            if (candidate.hasNonNull("ratingAvg") && candidate.get("ratingAvg").asDouble() > 0) {
                double avg = candidate.get("ratingAvg").asDouble();
                reasons.add("Đánh giá bạn đọc: " + String.format(Locale.US, "%.1f", avg) + " ⭐.");
            }
            if (candidate.hasNonNull("quantity") && candidate.get("quantity").asInt() > 0) {
                reasons.add("Kho sách sẵn có (" + candidate.get("quantity").asInt() + " cuốn sẵn sàng đặt mua).");
            }
            count++;
        }
        boolean isCompare = lowerPrompt.contains("so sanh") || lowerPrompt.contains("so sánh");
        String message = isCompare
                ? "Đã đối chiếu " + count + " cuốn sách thực tế trong kho SmartBook để so sánh theo yêu cầu của bạn."
                : "Đã đối chiếu " + count + " cuốn sách thực tế trong kho SmartBook theo tiêu chí tìm kiếm của bạn.";
        root.put("message", message);
        return root.toString();
    }

    private JsonNode readCandidates(String prompt) {
        int marker = prompt.indexOf(AiPromptTemplates.CANDIDATES_MARKER);
        if (marker < 0) {
            return null;
        }
        String json = prompt.substring(marker + AiPromptTemplates.CANDIDATES_MARKER.length()).trim();
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            return null;
        }
    }

    // ------------------------------------------------------ advisor gộp (1 lượt)

    /**
     * Lượt advisor gộp giả lập: tái dùng {@link #extract(String)} cho intent + criteria,
     * rồi ghép {@link #rank(String)} cho rankedBooks khi intent là tìm sách và có candidates.
     * Nhờ vậy kết quả criteria/message của eval vẫn giữ nguyên hành vi cũ.
     */
    private String advisor(String userPrompt) {
        JsonNode base;
        try {
            base = objectMapper.readTree(extract(userPrompt));
        } catch (Exception ex) {
            base = objectMapper.createObjectNode();
        }
        ObjectNode root = base != null && base.isObject()
                ? (ObjectNode) base : objectMapper.createObjectNode();
        ArrayNode ranked = root.putArray("rankedBooks");

        String intent = root.path("intent").asText("BOOK_SEARCH");
        boolean searchLike = "BOOK_SEARCH".equals(intent) || "BOOK_COMPARE".equals(intent)
                || "BOOK_EXPLAIN".equals(intent);
        JsonNode candidates = readCandidates(userPrompt);
        if (searchLike && candidates != null && candidates.isArray() && !candidates.isEmpty()) {
            JsonNode rankedResult = readJson(rank(userPrompt));
            if (rankedResult != null && rankedResult.path("rankedBooks").isArray()) {
                rankedResult.path("rankedBooks").forEach(ranked::add);
            }
            // Chỉ thay message bằng message xếp hạng khi đã trích được tiêu chí; câu mơ hồ
            // (criteria null, hỏi thêm) giữ nguyên message hỏi thêm của extract().
            boolean hasCriteria = root.path("criteria").isObject();
            String rankMessage = rankedResult == null ? "" : rankedResult.path("message").asText("");
            if (hasCriteria && !rankMessage.isBlank()) {
                root.put("message", rankMessage);
            }
        }
        return root.toString();
    }

    private JsonNode readJson(String content) {
        if (content == null) {
            return null;
        }
        try {
            return objectMapper.readTree(content);
        } catch (Exception ex) {
            return null;
        }
    }

    // ------------------------------------------------------ RAG (Phase 7)

    /**
     * Tổng hợp câu trả lời RAG giả lập: lấy chunk điểm cao nhất trong ngữ cảnh, trích dẫn
     * (documentId, page, chunkIndex) tương ứng — deterministic để test pipeline grounding
     * mà không cần LLM thật.
     */
    private String ragAnswer(String userPrompt) {
        String prompt = userPrompt == null ? "" : userPrompt;
        JsonNode context = readContext(prompt);
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode cited = root.putArray("citedSources");
        if (context == null || !context.isArray() || context.isEmpty()) {
            root.put("answer", "");
            return root.toString();
        }
        JsonNode top = context.path(0);
        String text = top.path("text").asText("");
        int sentenceEnd = Math.min(text.length(), 180);
        String snippet = text.substring(0, sentenceEnd).replaceAll("\\s+", " ").trim();
        root.put("answer", "Theo tài liệu (trang " + top.path("page").asInt() + "): " + snippet);
        ObjectNode source = cited.addObject();
        source.put("documentId", top.path("documentId").asText());
        source.put("page", top.path("page").asInt());
        source.put("chunkIndex", top.path("chunkIndex").asInt());
        return root.toString();
    }

    private JsonNode readContext(String prompt) {
        int marker = prompt.indexOf(AiPromptTemplates.RAG_CONTEXT_MARKER);
        if (marker < 0) {
            return null;
        }
        String json = prompt.substring(marker + AiPromptTemplates.RAG_CONTEXT_MARKER.length()).trim();
        try {
            return objectMapper.readTree(json).path("chunks");
        } catch (Exception ex) {
            return null;
        }
    }

    // ------------------------------------------------------ helpers

    private List<String> matchAll(String normalized, Map<String, String> dictionary) {
        List<String> result = new ArrayList<>();
        for (Map.Entry<String, String> entry : dictionary.entrySet()) {
            if (containsWord(normalized, entry.getKey()) && !result.contains(entry.getValue())) {
                result.add(entry.getValue());
            }
        }
        return result;
    }

    private String matchFirst(String normalized, Map<String, String> dictionary) {
        for (Map.Entry<String, String> entry : dictionary.entrySet()) {
            if (containsWord(normalized, entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** Khớp theo ranh giới chữ để tránh "java" khớp nhầm trong "javascript". */
    private boolean containsWord(String normalized, String keyword) {
        return Pattern.compile("(?<![\\p{L}\\p{Nd}])" + Pattern.quote(keyword) + "(?![\\p{L}\\p{Nd}])")
                .matcher(normalized)
                .find();
    }

    private String normalize(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        String decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "").replace('đ', 'd').trim();
    }
}
