package com.bookstore.ai.advisor;

import java.util.List;

/**
 * Kết quả LLM xếp hạng (chưa kiểm chứng) — xem {@link RecommendationValidator}.
 *
 * @param message câu tóm tắt của LLM
 * @param books   thứ tự sách do LLM đề xuất (bookId phải nằm trong candidates)
 */
public record RankingResult(String message, List<RankedBook> books) {

    /**
     * Một mục xếp hạng thô do LLM trả.
     *
     * @param bookId  id sách (chuỗi) — backend sẽ đối chiếu với candidates
     * @param score   điểm [0,1]
     * @param reasons lý do dựa trên metadata candidate
     */
    public record RankedBook(String bookId, Double score, List<String> reasons) {
    }
}
