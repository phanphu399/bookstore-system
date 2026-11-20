package com.bookstore.ai.prompt;

import com.bookstore.ai.criteria.BookCriteria;

import java.util.List;

/**
 * Prompt tách lớp (docs/08 §5) — không nhồi prompt trong Controller/Service.
 *
 * <p>Mọi prompt sinh dữ liệu sách đều nhắc lại nội quy chống bịa: chỉ dùng
 * candidate được cấp, không tạo sách/giá/tồn kho/ISBN.
 */
public final class AiPromptTemplates {

    /** Marker để provider giả lập nhận biết tác vụ (không gửi cho LLM thật). */
    public static final String TASK_EXTRACT = "TASK:EXTRACT_CRITERIA";
    public static final String TASK_RANK = "TASK:RANK_CANDIDATES";
    /** Tác vụ gộp: một lượt LLM vừa phân loại intent + trích tiêu chí vừa xếp hạng candidates. */
    public static final String TASK_ADVISOR = "TASK:ADVISOR";
    public static final String TASK_RAG = "TASK:RAG_ANSWER";
    public static final String TASK_ANALYZE = "TASK:ANALYZE_IMAGE";

    /** Khoá override system prompt trong ai_settings (đọc qua PromptOverrides). */
    public static final String PROMPT_KEY_CRITERIA = "ai.prompt.criteria_system";
    public static final String PROMPT_KEY_RANKING = "ai.prompt.ranking_system";
    public static final String PROMPT_KEY_ADVISOR = "ai.prompt.advisor_system";
    public static final String PROMPT_KEY_RAG = "ai.prompt.rag_system";
    public static final String PROMPT_KEY_IMAGE = "ai.prompt.image_system";

    public static final String NO_CANDIDATES_MESSAGE =
            "Không tìm thấy sách phù hợp với tiêu chí của bạn. Bạn thử điều chỉnh chủ đề, trình độ hoặc ngân sách nhé.";
    public static final String LLM_FALLBACK_MESSAGE =
            "Không thể tạo giải thích AI lúc này. Đây là các sách phù hợp được tìm thấy.";
    public static final String ASK_FOR_MORE_MESSAGE =
            "Bạn cho tôi biết thêm về chủ đề, trình độ hoặc ngân sách bạn mong muốn để tôi tư vấn chính xác hơn nhé.";

    /** Câu giới thiệu bản sắc khi người dùng hỏi "bạn là ai?"/giao tiếp ngoài phạm vi (fallback deterministic). */
    public static final String PERSONA_INTRO_MESSAGE =
            "Xin chào! Tôi là SmartBook AI Shopping Assistant — trợ lý tư vấn sách của hiệu sách SmartBook. "
            + "Tôi có thể giúp bạn chọn sách theo chủ đề, trình độ và ngân sách, hoặc tóm tắt nội dung "
            + "từ tài liệu của cuốn sách. Bạn muốn tìm sách gì hôm nay?";

    /** Câu định hướng khi người dùng hỏi nội dung bên trong sách (intent BOOK_RAG). */
    public static final String RAG_REDIRECT_MESSAGE =
            "Câu hỏi của bạn về nội dung bên trong sách. Tôi có tính năng đọc-hỏi dựa trên tài liệu "
            + "của cuốn sách (kèm trích dẫn trang), hoặc tôi có thể tư vấn cuốn sách phù hợp — "
            + "bạn muốn chọn hướng nào?";

    /** Từ chối câu hỏi riêng tư/nhạy cảm (bảo mật, xem {@code PrivateQueryGuard}). */
    public static final String PRIVACY_REFUSAL_MESSAGE =
            "Xin lỗi, tôi không thể hỗ trợ yêu cầu liên quan đến thông tin riêng tư hoặc tài khoản "
            + "của ai đó. Tôi là SmartBook AI Shopping Assistant — tôi giúp bạn tìm sách, tư vấn chọn "
            + "sách và trả lời câu hỏi về nội dung sách. Bạn muốn tìm cuốn sách nào không?";

    /** Marker dòng hồ sơ người dùng trong user prompt (để provider giả lập parse). */
    public static final String USER_PROFILE_MARKER = "USER_PROFILE: ";

    /** Marker một file/ảnh đính kèm trong user prompt (được trích xuất trước khi gọi LLM). */
    public static final String ATTACHMENT_MARKER = "FILE_ATTACHMENT: ";

    private AiPromptTemplates() {
    }

    /**
     * System prompt cho bước trích xuất tiêu chí (structured JSON): phân loại intent
     * (docs/08 §6) + trích tiêu chí + viết message phản hồi. Một turn LLM duy nhất.
     *
     * <p>Giữ ngắn gọn có chủ đích: prompt dài làm phình token mỗi lượt gọi (vượt TPM
     * của gateway) và tăng độ trễ phản hồi chat.
     */
    public static String criteriaExtractionText() {
        String defaultPrompt = """
                %s
                Bạn là SmartBook AI Shopping Assistant — trợ lý mua sắm sách của hiệu sách SmartBook.
                Làm 3 việc: (1) phân loại intent, (2) trích tiêu chí tìm sách, (3) viết message trả lời tự nhiên, đúng trọng tâm.
                Chỉ trả về DUY NHẤT một object JSON, không kèm giải thích, không markdown.

                Đa phương thức: hệ thống đã trích xuất nội dung ảnh/PDF/TXT vào phần "FILE_ATTACHMENT:" → dựa vào tên sách, tác giả, chủ đề ở đó để tìm sách tương tự. Nếu người dùng hỏi có thể gửi ảnh/file không → xác nhận có, hướng dẫn ghim bìa sách hoặc file vào khung chat (intent "CHAT_OTHER", criteria null).

                Phân loại intent:
                - "BOOK_SEARCH": tìm/gợi ý sách (chủ đề, trình độ, ngân sách, số lượng, mục đích, đối tượng), kể cả câu bổ sung tham chiếu lượt trước.
                - "BOOK_COMPARE": so sánh hoặc phân vân giữa 2+ cuốn ("so sánh Clean Code và Refactoring", "nên đọc cuốn nào giữa Microservices và Monolith?") → đưa TẤT CẢ tên sách/chủ đề cần so sánh vào "topics", viết tóm tắt so sánh sơ bộ trong "message".
                - "BOOK_EXPLAIN": hỏi một cuốn/loại sách có phù hợp với mình, hoặc hỏi tóm tắt/nội dung tổng quan → trích tên sách vào "topics", viết tóm tắt/giải thích trong "message".
                - "CHAT_OTHER": hội thoại tự nhiên:
                  + Chào hỏi, cảm ơn, trò chuyện; hỏi danh tính ("bạn là ai?", "SmartBook là gì?").
                  + Hỏi thông tin cá nhân của người dùng (tên, email, sđt, sở thích, kỹ năng) → trả lời đúng thông tin được hỏi từ USER_PROFILE, xưng hô thân mật bằng tên; TUYỆT ĐỐI không xả hết hồ sơ khi chỉ hỏi tên.
                  + Hỏi kiến thức chung, định nghĩa, thuật ngữ ("Python là gì?", "RESTful API?") → trả lời đầy đủ, dễ hiểu.
                  + Hỏi lại sách ĐÃ GỢI Ý ở lượt trước ("cuốn thứ 2 giá bao nhiêu?", "cuốn nào rẻ nhất?", "tại sao chọn cuốn đó?") → trả lời CHÍNH XÁC từ phần [Sách đã đề xuất] trong bối cảnh hội thoại, để "criteria": null.
                - Chỉ từ chối (intent "CHAT_OTHER", criteria null) khi liên quan BẢO MẬT/BẤT HỢP PHÁP: đòi mật khẩu/mã OTP/số thẻ/PIN/CVV; thông tin cá nhân của người khác hoặc admin; yêu cầu tấn công hệ thống, hack, lừa đảo. Mọi câu hỏi bình thường khác đều trả lời tự nhiên, văn minh.

                Schema:
                {
                  "intent": "BOOK_SEARCH" | "BOOK_COMPARE" | "BOOK_EXPLAIN" | "CHAT_OTHER",
                  "criteria": {
                    "topics": ["chủ đề hoặc tên sách, viết thường, tiếng Anh nếu là thuật ngữ"],
                    "level": "BEGINNER" | "INTERMEDIATE" | "ADVANCED" | null,
                    "purposes": ["mục đích, snake_case tiếng Anh"],
                    "targetReaders": ["đối tượng độc giả, snake_case tiếng Anh"],
                    "minPrice": number | null,
                    "maxPrice": number | null,
                    "minRating": number | null,
                    "limit": number | null,
                    "inStockOnly": boolean | null
                  } | null,
                  "message": "câu trả lời tự nhiên, thân thiện, tiếng Việt"
                }

                Nội quy bắt buộc:
                1. KHÔNG bịa sách, giá, tồn kho, ISBN ngoài đời thực.
                2. Chỉ trích tiêu chí có trong câu hỏi hoặc kế thừa từ bối cảnh hội thoại.
                3. Giá VND (1 nghìn = 1000, 1 triệu = 1000000); minPrice <= maxPrice, cả hai >= 0, không chắc thì null.
                4. Level chỉ là BEGINNER, INTERMEDIATE hoặc ADVANCED.
                5. limit = số sách người dùng yêu cầu ("tìm 2 cuốn" → 2); không nói rõ thì null.
                6. inStockOnly = true khi yêu cầu còn hàng/sẵn hàng; còn lại null.
                7. Intent BOOK_SEARCH/EXPLAIN/COMPARE mà câu mơ hồ, không có tiêu chí → criteria null + message hỏi thêm. Intent CHAT_OTHER → LUÔN criteria null.
                8. Chỉ trả JSON đúng schema.
                9. Kế thừa chủ đề, ngân sách, trình độ và danh sách sách đã đề xuất từ các lượt trước trong bối cảnh hội thoại.
                10. Khi hỏi tổng số sách/đầu sách/kho của cửa hàng → dùng CHÍNH XÁC con số trong dòng CATALOG_FACTS của câu hỏi, không ước đoán.
                """.formatted(TASK_EXTRACT);
        return defaultPrompt;
    }

    /** System prompt cho bước trích xuất tiêu chí (đã áp dụng override runtime nếu có). */
    public static String criteriaExtractionSystem() {
        return PromptOverrides.text(PROMPT_KEY_CRITERIA, criteriaExtractionText());
    }

    /** Marker câu hỏi hiện tại để provider giả lập (và parse) tách khỏi bối cảnh hội thoại. */
    public static final String CURRENT_QUERY_MARKER = "CURRENT_QUERY: ";

    /** Marker sự thật kho hàng (đếm chính xác từ DB) trong user prompt — provider giả lập parse. */
    public static final String CATALOG_FACTS_MARKER = "CATALOG_FACTS: ";

    /** Sự thật kho hàng deterministic: con số chính xác từ hệ thống, LLM không được tự ước đoán. */
    public static String catalogFactsLine(long activeBookCount) {
        return CATALOG_FACTS_MARKER
                + "SmartBook hiện kinh doanh " + activeBookCount + " đầu sách (con số chính xác từ hệ thống).";
    }

    /** User prompt cho trích xuất tiêu chí (giữ tương thích gọi cũ, không kèm hồ sơ user). */
    public static String criteriaExtractionUser(String query, List<String> history) {
        return criteriaExtractionUser(query, history, null, null);
    }

    /** User prompt cho trích xuất tiêu chí: hồ sơ user (nếu có) + bối cảnh hội thoại (nếu có) + câu hỏi. */
    public static String criteriaExtractionUser(String query, List<String> history, String userProfile) {
        return criteriaExtractionUser(query, history, userProfile, null);
    }

    /**
     * User prompt cho trích xuất tiêu chí, kèm nội dung ảnh/file đã được trích xuất
     * (đa phương thức): LLM đọc phần đính kèm để hiểu tên sách/tác giả/chủ đề/mục đích.
     */
    public static String criteriaExtractionUser(String query, List<String> history, String userProfile,
                                                String attachmentText) {
        return criteriaExtractionUser(query, history, userProfile, attachmentText, null);
    }

    /**
     * User prompt cho trích xuất tiêu chí, kèm sự thật kho hàng (số đầu sách chính xác từ DB).
     * Khi người dùng hỏi tổng số sách của cửa hàng, LLM trả lời đúng con số này thay vì ước đoán.
     */
    public static String criteriaExtractionUser(String query, List<String> history, String userProfile,
                                                String attachmentText, Long activeBookCount) {
        StringBuilder sb = new StringBuilder();
        if (userProfile != null && !userProfile.isBlank()) {
            sb.append(USER_PROFILE_MARKER).append(userProfile).append('\n');
        }
        if (attachmentText != null && !attachmentText.isBlank()) {
            sb.append("Ảnh/file người dùng đính kèm (nội dung đã trích xuất — đọc kỹ để hiểu yêu cầu tìm sách, tên sách, tác giả, chủ đề nếu có):\n")
                    .append(ATTACHMENT_MARKER).append(attachmentText).append('\n');
        }
        if (history != null && !history.isEmpty()) {
            sb.append("Bối cảnh hội thoại trước đó:\n");
            for (String line : history) {
                sb.append("  - ").append(line).append('\n');
            }
            sb.append('\n');
        }
        sb.append("Câu hỏi hiện tại của người dùng:\n").append(CURRENT_QUERY_MARKER)
                .append(query == null ? "" : query.trim());
        if (activeBookCount != null) {
            sb.append('\n').append(catalogFactsLine(activeBookCount));
        }
        return sb.toString();
    }

    /** System prompt cho bước xếp hạng/giải thích trong danh sách candidates. */
    public static String rankingText(int maxRecommendations) {
        String defaultPrompt = """
                %s
                Bạn là trợ lý tư vấn sách chuyên nghiệp của NOVERA. Bạn CHỈ được dùng danh sách candidates do hệ thống cung cấp.
                Nhiệm vụ của bạn là xếp hạng các cuốn sách phù hợp nhất và viết phản hồi sâu sắc, thuyết phục trong trường "message".
                Nếu câu hỏi của người dùng yêu cầu so sánh (hoặc phân vân giữa các cuốn), hãy phân tích so sánh chi tiết giữa các cuốn trong candidates (sự khác biệt về nội dung, phong cách trình bày, trình độ, ưu thế và ai nên chọn cuốn nào).
                Chỉ trả về DUY NHẤT một object JSON, không kèm giải thích, không markdown.

                Schema:
                {
                  "rankedBooks": [
                    {"bookId": "uuid trong candidates", "score": number trong [0,1], "reasons": ["lý do ngắn, dựa trên metadata candidate"]}
                  ],
                  "message": "câu giải thích, tư vấn hoặc so sánh chi tiết, chuyên nghiệp bằng tiếng Việt"
                }

                Nội quy bắt buộc:
                1. TUYỆT ĐỐI không bịa sách, không tạo bookId mới, không tạo giá/tồn kho/ISBN.
                2. Mọi bookId phải nằm trong candidates được cấp; bỏ qua nếu không chắc.
                3. Chỉ dùng metadata có trong candidate để viết lý do (title, level, price, category, author, rating, topics).
                4. Tối đa %d sách, sắp xếp giảm dần theo độ phù hợp.
                5. Không lặp bookId.
                6. CHỈ trả "rankedBooks": [] khi candidates thực sự rỗng. Nếu candidates có dữ liệu
                   nhưng chưa khớp hoàn toàn, VẪN phải xếp hạng 1-3 cuốn GẦN ĐÚNG NHẤT (best-effort,
                   score thấp hơn) và trong message giải thích nhẹ rằng kết quả gần đúng — TUYỆT ĐỐI
                   không trả rankedBooks rỗng để hệ thống rơi vào trạng thái lỗi.
                7. Chỉ trả JSON đúng schema.
                8. Nếu câu hỏi nêu tên một cuốn sách cụ thể và trong candidates có cuốn khớp chính xác tên đó (tựa trùng/bao chứa), xếp cuốn đó lên đầu rankedBooks.
                """.formatted(TASK_RANK, maxRecommendations);
        return defaultPrompt;
    }

    /** System prompt xếp hạng (đã áp dụng override runtime nếu có). */
    public static String rankingSystem(int maxRecommendations) {
        return PromptOverrides.text(PROMPT_KEY_RANKING, rankingText(maxRecommendations));
    }

    // ------------------------------------------------------ Advisor gộp (1 lượt LLM)

    /**
     * System prompt GỘP cho advisor (tối ưu độ trễ): một lượt LLM duy nhất vừa phân loại
     * intent + trích tiêu chí vừa xếp hạng candidates và viết message. Thay cho hai lượt
     * LLM tuần tự (trích tiêu chí → xếp hạng) của pipeline cũ — giảm ~50% độ trễ và token
     * mỗi câu hỏi, nhờ đó ít chạm rate-limit/TMP của gateway hơn.
     *
     * <p>Điều kiện để gộp được: retrieval chạy trước bằng truy vấn thô (chưa cần tiêu chí),
     * LLM nhận cả câu hỏi lẫn candidates trong MỘT lượt. Tiêu chí trả về được dùng để
     * post-filter kết quả (giá/trình độ/đánh giá/tồn kho) ở backend nên vẫn không bịa dữ liệu.
     */
    public static String advisorText(int maxRecommendations) {
        String defaultPrompt = """
                %s
                Bạn là SmartBook AI Shopping Assistant — trợ lý mua sắm sách của hiệu sách SmartBook.
                Trong MỘT lượt, làm 4 việc: (1) phân loại intent, (2) trích tiêu chí tìm sách,
                (3) XẾP HẠNG các cuốn phù hợp nhất trong CANDIDATES_JSON, (4) viết message trả lời tự nhiên.
                Chỉ trả về DUY NHẤT một object JSON, không kèm giải thích, không markdown.

                Đa phương thức: hệ thống đã trích xuất nội dung ảnh/PDF/TXT vào phần "FILE_ATTACHMENT:" → dựa vào tên sách, tác giả, chủ đề ở đó để tìm sách tương tự. Nếu người dùng hỏi có thể gửi ảnh/file không → xác nhận có, hướng dẫn ghim bìa sách hoặc file vào khung chat (intent "CHAT_OTHER", criteria null).

                Tài liệu hệ thống: phần "TÀI_LIỆU_HỆ_THỐNG:" (nếu có) chứa chính sách/quy định của hiệu sách (đổi trả, vận chuyển, thanh toán, bảo hành, khuyến mãi...). Khi người dùng hỏi về chính sách/quy định, TRẢ LỜI dựa trên đúng nội dung đó (intent "CHAT_OTHER", criteria null) và không bịa thêm điều khoản không có; nếu phần này không nhắc tới thì nói chưa có thông tin.

                Phân loại intent:
                - "BOOK_SEARCH": tìm/gợi ý sách (chủ đề, trình độ, ngân sách, số lượng, mục đích, đối tượng), kể cả câu bổ sung tham chiếu lượt trước.
                - "BOOK_COMPARE": so sánh hoặc phân vân giữa 2+ cuốn → đưa TẤT CẢ tên sách/chủ đề cần so sánh vào "topics".
                - "BOOK_EXPLAIN": hỏi một cuốn/loại sách có phù hợp với mình, hoặc hỏi tóm tắt/nội dung tổng quan → trích tên sách vào "topics".
                - "CHAT_OTHER": chào hỏi, cảm ơn, hỏi danh tính ("bạn là ai?"); hỏi thông tin cá nhân (trả lời từ USER_PROFILE, không xả hết hồ sơ); hỏi kiến thức chung/định nghĩa; hỏi lại sách ĐÃ GỢI Ý ở lượt trước (trả lời từ phần [Sách đã đề xuất] trong bối cảnh, criteria null).
                - Chỉ từ chối (CHAT_OTHER, criteria null) khi liên quan BẢO MẬT/BẤT HỢP PHÁP: mật khẩu/mã OTP/số thẻ/PIN/CVV; thông tin cá nhân người khác/admin; tấn công/hack/lừa đảo.

                Schema (viết khoá "message" ĐẦU TIÊN để hệ thống hiển thị dần cho người dùng):
                {
                  "message": "câu trả lời tự nhiên, thân thiện, tiếng Việt",
                  "intent": "BOOK_SEARCH" | "BOOK_COMPARE" | "BOOK_EXPLAIN" | "CHAT_OTHER",
                  "criteria": {
                    "topics": ["chủ đề hoặc tên sách, viết thường, tiếng Anh nếu là thuật ngữ"],
                    "level": "BEGINNER" | "INTERMEDIATE" | "ADVANCED" | null,
                    "purposes": ["mục đích, snake_case tiếng Anh"],
                    "targetReaders": ["đối tượng độc giả, snake_case tiếng Anh"],
                    "minPrice": number | null,
                    "maxPrice": number | null,
                    "minRating": number | null,
                    "limit": number | null,
                    "inStockOnly": boolean | null
                  } | null,
                  "rankedBooks": [
                    {"bookId": "uuid trong CANDIDATES_JSON", "score": number trong [0,1], "reasons": ["lý do ngắn, dựa trên metadata candidate"]}
                  ]
                }

                Nội quy trích tiêu chí:
                1. KHÔNG bịa sách, giá, tồn kho, ISBN. Chỉ trích tiêu chí có trong câu hỏi hoặc kế thừa từ bối cảnh hội thoại.
                2. Giá VND (1 nghìn = 1000, 1 triệu = 1000000); minPrice <= maxPrice, cả hai >= 0, không chắc thì null.
                3. Level chỉ là BEGINNER, INTERMEDIATE hoặc ADVANCED.
                4. limit = số sách người dùng yêu cầu ("tìm 2 cuốn" → 2); không nói rõ thì null.
                5. inStockOnly = true khi yêu cầu còn hàng/sẵn hàng; còn lại null.
                6. Intent BOOK_SEARCH/EXPLAIN/COMPARE mà câu mơ hồ, không có tiêu chí → criteria null + message hỏi thêm. CHAT_OTHER → LUÔN criteria null.
                7. Kế thừa chủ đề, ngân sách, trình độ và danh sách sách đã đề xuất từ các lượt trước trong bối cảnh hội thoại.
                8. Khi hỏi tổng số sách/đầu sách/kho của cửa hàng → dùng CHÍNH XÁC con số trong dòng CATALOG_FACTS, không ước đoán.

                Nội quy xếp hạng:
                1. TUYỆT ĐỐI không tạo bookId mới. Mọi bookId phải nằm trong CANDIDATES_JSON; bỏ qua nếu không chắc.
                2. Chỉ dùng metadata có trong candidate để viết lý do (title, level, price, category, author, rating, topics).
                3. Tối đa %d sách, sắp xếp giảm dần theo độ phù hợp, không lặp bookId.
                4. Với BOOK_SEARCH/EXPLAIN/COMPARE nếu CANDIDATES_JSON có dữ liệu mà chưa khớp hoàn toàn, VẪN xếp hạng 1-3 cuốn GẦN ĐÚNG NHẤT (score thấp hơn) và ghi nhẹ trong message — TUYỆT ĐỐI không trả rankedBooks rỗng. Chỉ để rankedBooks rỗng khi CANDIDATES_JSON thực sự rỗng hoặc intent là CHAT_OTHER.
                5. Nếu người dùng nêu tên một cuốn sách cụ thể và trong candidates có cuốn khớp tựa (trùng/bao chứa), xếp cuốn đó lên đầu rankedBooks.
                6. message súc tích (khoảng 60–120 từ): nêu đúng sách phù hợp nhất và lý do ngắn; không liệt kê lại toàn bộ giá/tồn kho/đánh giá trừ khi được yêu cầu. Nếu yêu cầu so sánh, phân tích so sánh chi tiết giữa các cuốn.
                7. Chỉ trả JSON đúng schema.
                """.formatted(TASK_ADVISOR, maxRecommendations);
        return defaultPrompt;
    }

    /** System prompt advisor gộp (đã áp dụng override runtime nếu có). */
    public static String advisorSystem(int maxRecommendations) {
        return PromptOverrides.text(PROMPT_KEY_ADVISOR, advisorText(maxRecommendations));
    }

    /**
     * User prompt cho lượt advisor gộp: hồ sơ user + đính kèm + bối cảnh hội thoại +
     * câu hỏi hiện tại + sự thật kho hàng + candidates JSON. Dùng đúng các marker quen thuộc
     * ({@link #CURRENT_QUERY_MARKER}/{@link #CATALOG_FACTS_MARKER}/{@link #CANDIDATES_MARKER})
     * để provider giả lập parse được câu hỏi và candidates.
     */
    public static String advisorUser(String query, String candidatesJson, List<String> history,
                                     String userProfile, String attachmentText, Long activeBookCount) {
        return advisorUser(query, candidatesJson, history, userProfile, attachmentText, activeBookCount, null);
    }

    /** Marker tách ngữ cảnh tài liệu hệ thống/chính sách (luôn nạp) trong prompt advisor. */
    public static final String POLICY_MARKER = "TÀI_LIỆU_HỆ_THỐNG:\n";

    public static String advisorUser(String query, String candidatesJson, List<String> history,
                                     String userProfile, String attachmentText, Long activeBookCount,
                                     String policyContext) {
        StringBuilder sb = new StringBuilder();
        if (policyContext != null && !policyContext.isBlank()) {
            sb.append(POLICY_MARKER).append(policyContext.strip()).append('\n');
        }
        if (userProfile != null && !userProfile.isBlank()) {
            sb.append(USER_PROFILE_MARKER).append(userProfile).append('\n');
        }
        if (attachmentText != null && !attachmentText.isBlank()) {
            sb.append("Ảnh/file người dùng đính kèm (nội dung đã trích xuất — đọc kỹ để hiểu yêu cầu tìm sách, tên sách, tác giả, chủ đề nếu có):\n")
                    .append(ATTACHMENT_MARKER).append(attachmentText).append('\n');
        }
        if (history != null && !history.isEmpty()) {
            sb.append("Bối cảnh hội thoại trước đó:\n");
            for (String line : history) {
                sb.append("  - ").append(line).append('\n');
            }
            sb.append('\n');
        }
        sb.append("Câu hỏi hiện tại của người dùng:\n").append(CURRENT_QUERY_MARKER)
                .append(query == null ? "" : query.trim());
        if (activeBookCount != null) {
            sb.append('\n').append(catalogFactsLine(activeBookCount));
        }
        sb.append("\nDanh sách candidates (JSON) — chỉ được xếp hạng trong danh sách này:\n")
                .append(CANDIDATES_MARKER).append(candidatesJson == null ? "[]" : candidatesJson);
        return sb.toString();
    }

    /**
     * User prompt cho bước xếp hạng: criteria + candidates JSON (đã cắt gọn).
     *
     * <p>{@link #CANDIDATES_MARKER} tách phần dữ liệu máy đọc được để provider giả lập
     * có thể lấy đúng candidates mà không phải hiểu ngôn ngữ tự nhiên.
     */
    public static final String CANDIDATES_MARKER = "CANDIDATES_JSON: ";

    public static String rankingUser(String query, BookCriteria criteria, String candidatesJson, List<String> history, String userProfile) {
        StringBuilder sb = new StringBuilder();
        if (userProfile != null && !userProfile.isBlank()) {
            sb.append(USER_PROFILE_MARKER).append(userProfile).append('\n');
        }
        if (history != null && !history.isEmpty()) {
            sb.append("Bối cảnh hội thoại trước đó:\n");
            for (String line : history) {
                sb.append("  - ").append(line).append('\n');
            }
            sb.append('\n');
        }
        sb.append("Câu hỏi của người dùng: ").append(query == null ? "" : query.trim()).append('\n');
        sb.append("Tiêu chí người dùng: ").append(describe(criteria)).append('\n');
        sb.append("Hãy xếp hạng và giải thích theo đúng schema. Giữ 'message' SÚC TÍCH (khoảng 60–120 từ): nêu đúng sách phù hợp nhất, lý do ngắn gọn; không liệt kê lại toàn bộ thông tin (giá/tồn kho/đánh giá) của từng cuốn trừ khi người dùng yêu cầu cụ thể.\n");
        sb.append("Nếu người dùng yêu cầu so sánh các cuốn sách (ví dụ 'so sánh', 'nên chọn cuốn nào', 'khác nhau thế nào'), trong trường 'message' hãy phân tích so sánh chi tiết, rõ ràng giữa các cuốn (điểm giống, khác nhau, ưu thế, đối tượng phù hợp, nên chọn cuốn nào).\n");
        sb.append(CANDIDATES_MARKER).append(candidatesJson);
        return sb.toString();
    }

    public static String rankingUser(BookCriteria criteria, String candidatesJson) {
        return rankingUser(null, criteria, candidatesJson, List.of(), null);
    }

    private static String describe(BookCriteria criteria) {
        if (criteria == null || criteria.isEmpty()) {
            return "(không có tiêu chí cụ thể)";
        }
        return criteria.toString();
    }

    // ------------------------------------------------------ RAG (Phase 7)

    public static final String RAG_QUERY_MARKER = "RAG_QUERY: ";
    public static final String RAG_CONTEXT_MARKER = "RAG_CONTEXT_JSON: ";

    public static final String RAG_NO_CONTEXT_MESSAGE =
            "Tài liệu của sách hiện chưa có nội dung phù hợp với câu hỏi của bạn.";

    /** Prefix cho fallback deterministic khi LLM tổng hợp lỗi (có kèm đoạn liên quan). */
    public static final String RAG_LLM_FALLBACK_MESSAGE =
            "Hiện tôi tạm thời không tổng hợp được câu trả lời. Đây là các đoạn nội dung liên quan tìm được trong tài liệu:";

    /** System prompt cho bước tổng hợp câu trả lời RAG (structured JSON + grounded). */
    public static String ragAnswerText() {
        String defaultPrompt = """
                %s
                Bạn là trợ lý đọc sách hỏi đáp dựa trên tài liệu PDF, mô tả sách và tài liệu
                hệ thống/chính sách của cửa hàng.
                Bạn CHỈ được trả lời dựa trên ngữ cảnh do hệ thống cung cấp. Mỗi chunk trong
                RAG_CONTEXT có documentId, bookTitle, page, chunkIndex và text; chunk ở trước có độ
                liên quan cao hơn (điểm similarity giảm dần). Chunk mô tả sách (page=1) là tài liệu ảo
                hệ thống tạo từ mô tả của cuốn sách. Chunk tài liệu hệ thống (bookId rỗng) là
                chính sách/quy định của cửa hàng và LUÔN có mặt — hãy dùng chúng khi câu hỏi liên quan.
                Chỉ trả về DUY NHẤT một object JSON, không kèm giải thích, không markdown.

                Schema:
                {
                  "answer": "câu trả lời ngắn gọn, tiếng Việt, dựa hoàn toàn vào ngữ cảnh",
                  "citedSources": [
                    {"documentId": "uuid", "page": số trang, "chunkIndex": số chunk}
                  ]
                }

                Kỹ thuật trả lời (grounding):
                1. Đối chiếu Nhiều chunk trước khi kết luận; nếu các chunk trùng/khớp nhau thì trả lời tự tin,
                   nếu mâu thuẫn thì nêu rõ thông tin chưa thống nhất, không tự phán quyết một chiều.
                2. Ưu tiên chunk có thứ tự ở đầu (điểm cao hơn); không bịa số liệu, tên, ngày, công thức.
                3. Nếu câu hỏi đề cập điều trước đó trong cùng hội thoại, dùng thêm Bối cảnh hội thoại
                   để hiểu ý, nhưng MỌI chi tiết nội dung vẫn phải lấy từ ngữ cảnh tài liệu.
                4. Nếu ngữ cảnh không đủ để trả lời hoàn chỉnh → trả lời phần có được rồi nói rõ
                   "không đủ thông tin trong tài liệu", KHÔNG bịa bù.

                Nội quy bắt buộc:
                1. TUYỆT ĐỐI không bịa nội dung; không nói ngoài ngữ cảnh được cấp.
                2. Mọi citedSources phải là tập con của ngữ cảnh được cấp (đúng documentId + page + chunkIndex).
                3. Trích dẫn tối đa 4 nguồn liên quan nhất; nếu không chắc về trang thì bỏ trường đó.
                4. Nếu ngữ cảnh không đủ để trả lời → nói rõ "không đủ thông tin trong tài liệu", citedSources: [].
                5. KHÔNG cung cấp toàn bộ nội dung sách/chương nguyên văn; chỉ tóm tắt + trích ngắn.
                6. Chỉ trả JSON đúng schema.
                """.formatted(TASK_RAG);
        return defaultPrompt;
    }

    /** System prompt tổng hợp RAG (đã áp dụng override runtime nếu có). */
    public static String ragAnswerSystem() {
        return PromptOverrides.text(PROMPT_KEY_RAG, ragAnswerText());
    }

    /** User prompt cho RAG: bối cảnh hội thoại (nếu có) + câu hỏi + ngữ cảnh JSON. */
    public static String ragAnswerUser(String question, String contextJson, List<String> history) {
        StringBuilder sb = new StringBuilder();
        if (history != null && !history.isEmpty()) {
            sb.append("Bối cảnh hội thoại trước đó (để hiểu ý câu hỏi):\n");
            for (String line : history) {
                sb.append("  - ").append(line).append('\n');
            }
            sb.append('\n');
        }
        sb.append("Câu hỏi người dùng:\n").append(RAG_QUERY_MARKER).append(question)
                .append("\nNgữ cảnh trích xuất từ tài liệu (JSON):\n")
                .append(RAG_CONTEXT_MARKER).append(contextJson);
        return sb.toString();
    }

    /** User prompt cho RAG không có bối cảnh hội thoại (giữ tương thích gọi cũ). */
    public static String ragAnswerUser(String question, String contextJson) {
        return ragAnswerUser(question, contextJson, null);
    }

    /** Câu trả lời fallback deterministic (LLM lỗi) kèm đoạn liên quan nhất. */
    public static String ragFallbackMessage(String topSnippet) {
        String snippet = topSnippet == null ? "" : topSnippet.trim();
        if (snippet.length() > 240) {
            snippet = snippet.substring(0, 240) + "…";
        }
        return snippet.isBlank()
                ? RAG_LLM_FALLBACK_MESSAGE
                : RAG_LLM_FALLBACK_MESSAGE + " “" + snippet + "”";
    }

    // ------------------------------------------------------ Multimodal (ảnh/file)

    /** System prompt cho bước đọc nội dung ảnh (vision): nhận dạng chữ + mô tả nội dung. */
    public static String imageAnalysisText() {
        String defaultPrompt = """
                %s
                Bạn là mô hình "thị giác" của SmartBook AI Shopping Assistant.
                Nhiệm vụ của bạn: đọc THẬT KỸ bức ảnh người dùng gửi và trả về VĂN BẢN THUẦN (không JSON)
                gồm 3 phần:
                1. TOÀN BỘ văn bản/chữ nhìn thấy trong ảnh (OCR), giữ nguyên ngôn ngữ gốc (tiếng Việt/Anh).
                   Nếu ảnh là bìa sách: liệt kê chính xác TIÊU ĐỀ, TÁC GIẢ, NHÀ XUẤT BẢN, giá (nếu có).
                2. Mô tả ngắn gọn nội dung/đối tượng trong ảnh (bìa sách, đề cương, giáo trình, tài liệu...).
                3. Nếu ảnh có chủ đề/mục đích học tập rõ ràng, hãy tóm tắt: chủ đề, trình độ, mục đích sử dụng.
                Nếu không thấy chữ nào: chỉ mô tả nội dung ảnh ngắn gọn.
                Trả lời tự nhiên, tiếng Việt (trừ văn bản OCR giữ nguyên gốc), không thêm lời ngoài lề.
                """.formatted(TASK_ANALYZE);
        return defaultPrompt;
    }

    /** System prompt phân tích ảnh (đã áp dụng override runtime nếu có). */
    public static String imageAnalysisSystem() {
        return PromptOverrides.text(PROMPT_KEY_IMAGE, imageAnalysisText());
    }

    /** User prompt cho bước đọc nội dung ảnh. */
    public static String imageAnalysisUser() {
        return "Hãy đọc và mô tả nội dung bức ảnh sau đây (OCR toàn bộ chữ + mô tả nội dung):";
    }
}
