package com.bookstore.ai.advisor;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Yêu cầu AI Book Advisor (docs/07 §7, docs/08 §4).
 *
 * @param query          câu hỏi tự nhiên của người dùng
 * @param conversationId hội thoại cũ (optional) để lưu tiếp lịch sử
 * @param attachments    ảnh/file đã được phân tích (nội dung dạng text) — đa phương thức
 * @param history        lượt chat gần nhất do client gửi kèm — ngữ cảnh đa lượt cho
 *                       khách vãng lai (không có hội thoại server) và dự phòng khi
 *                       hội thoại server chưa/không truy cập được
 */
public record AiAdvisorRequest(
        @NotBlank(message = "Câu hỏi không được để trống")
        @Size(max = 500, message = "Câu hỏi tối đa 500 ký tự")
        String query,

        UUID conversationId,

        @Valid
        List<AttachmentPart> attachments,

        @Valid
        @Size(max = 12, message = "Lịch sử hội thoại tối đa 12 lượt")
        List<ChatTurn> history
) {

    public AiAdvisorRequest(String query, UUID conversationId) {
        this(query, conversationId, null, null);
    }

    public AiAdvisorRequest(String query, UUID conversationId, List<AttachmentPart> attachments) {
        this(query, conversationId, attachments, null);
    }

    /**
     * Một lượt chat trong lịch sử client gửi kèm (vai trò + nội dung).
     *
     * @param role    "USER" hoặc "ASSISTANT"
     * @param content nội dung tin nhắn (đã cắt ngắn phía client)
     */
    public record ChatTurn(
            @NotBlank(message = "Vai trò lượt lịch sử không được để trống")
            @Size(max = 20, message = "Vai trò lượt lịch sử không hợp lệ")
            String role,

            @NotBlank(message = "Nội dung lượt lịch sử không được để trống")
            @Size(max = 2_000, message = "Nội dung một lượt lịch sử quá dài")
            String content
    ) {
    }

    /**
     * Một file/ảnh đính kèm đã được trích xuất thành text (xem endpoint
     * {@code /api/ai/attachments/analyze}).
     *
     * @param name     tên file gốc (hiển thị trong phản hồi)
     * @param mimeType MIME type gốc
     * @param content  nội dung dạng text đã trích xuất
     */
    public record AttachmentPart(
            @NotBlank(message = "Tên file đính kèm không được để trống")
            @Size(max = 255, message = "Tên file đính kèm quá dài")
            String name,

            @Size(max = 100, message = "MIME type đính kèm không hợp lệ")
            String mimeType,

            @NotBlank(message = "Nội dung đính kèm không được để trống")
            @Size(max = 30_000, message = "Nội dung của một file đính kèm quá lớn")
            String content
    ) {
    }
}
