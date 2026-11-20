package com.bookstore.ai.intent;

/**
 * Intent định tuyến của AI Book Advisor (docs/08 §6).
 *
 * <p>LLM phân loại qua bước trích tiêu chí; mọi intent lỗi/không chắc đều
 * fallback về {@link #BOOK_SEARCH} (an toàn nhất). CHAT_OTHER/BOOK_RAG khi
 * không có tiêu chí sẽ được xử lý như hội thoại (không gọi retrieval).
 */
public final class AiIntents {

    /** Người dùng muốn tìm sách mới (chủ đề, trình độ, ngân sách...). */
    public static final String BOOK_SEARCH = "BOOK_SEARCH";

    /** Hỏi về nội dung bên trong một cuốn sách ("cuốn X nói gì về Y?"). */
    public static final String BOOK_RAG = "BOOK_RAG";

    /** Hỏi về sách cụ thể có phù hợp với mình không (định hướng search). */
    public static final String BOOK_EXPLAIN = "BOOK_EXPLAIN";

    /** So sánh 2 hoặc nhiều cuốn sách (khác biệt, đối tượng phù hợp, ưu nhược điểm). */
    public static final String BOOK_COMPARE = "BOOK_COMPARE";

    /** Ngoài phạm vi tư vấn (chào hỏi, "bạn là ai?", cảm ơn, phiếm...) — trả lời giới hạn. */
    public static final String CHAT_OTHER = "CHAT_OTHER";

    private AiIntents() {
    }
}