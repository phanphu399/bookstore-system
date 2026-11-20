package com.bookstore.ai.llm;

/**
 * Kết quả một lượt gọi LLM (chỉ giữ phần nội dung cần cho advisor).
 *
 * @param content văn bản LLM trả về (thường là JSON theo schema yêu cầu)
 */
public record LlmResult(String content) {
}
