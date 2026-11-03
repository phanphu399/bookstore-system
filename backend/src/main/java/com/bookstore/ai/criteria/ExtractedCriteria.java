package com.bookstore.ai.criteria;

import com.bookstore.ai.intent.AiIntents;

/**
 * Kết quả trích xuất tiêu chí từ LLM, đã validate an toàn.
 *
 * @param intent   intent phân loại (mặc định {@link AiIntents#BOOK_SEARCH})
 * @param criteria tiêu chí đã chuẩn hoá; null khi câu quá mơ hồ (hỏi thêm)
 * @param message  câu phản hồi ngắn gọn của LLM
 */
public record ExtractedCriteria(String intent, BookCriteria criteria, String message) {

    public boolean needsMoreInfo() {
        return criteria == null || criteria.isEmpty();
    }

    public static ExtractedCriteria empty(String message) {
        return new ExtractedCriteria(AiIntents.BOOK_SEARCH, null, message);
    }
}
