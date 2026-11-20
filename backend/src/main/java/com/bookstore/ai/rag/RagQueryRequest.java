package com.bookstore.ai.rag;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Yêu cầu RAG (docs/07 §7.4, docs/09 §4). Bắt buộc đăng nhập + {@code ai:use}.
 *
 * @param question       câu hỏi của người dùng về nội dung tài liệu của sách
 * @param bookId         tuỳ chọn: chỉ tìm trong tài liệu của sách này
 * @param documentId     tuỳ chọn: chỉ tìm trong tài liệu cụ thể này
 * @param conversationId tuỳ chọn: id hội thoại để nối tiếp (kind=RAG)
 */
public record RagQueryRequest(
        @NotBlank(message = "Câu hỏi không được để trống.")
        @Size(max = 500, message = "Câu hỏi tối đa 500 ký tự.")
        String question,
        UUID bookId,
        UUID documentId,
        UUID conversationId
) {
}