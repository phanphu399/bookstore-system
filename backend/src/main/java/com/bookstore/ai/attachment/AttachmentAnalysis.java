package com.bookstore.ai.attachment;

/**
 * Kết quả phân tích ảnh/file đính kèm — nội dung đã được trích xuất (vision/text) để
 * đưa vào pipeline AI advisor như context đa phương thức.
 *
 * @param name         tên file gốc
 * @param mimeType     MIME type của file
 * @param kind         loại: IMAGE / PDF / TEXT
 * @param content      nội dung dạng văn bản đã trích xuất (có giới hạn độ dài)
 * @param usedFallback true khi phải dùng fallback (vd provider vision không có)
 * @param provider     tên provider đã đọc ảnh (nếu có)
 * @param model        model đã đọc ảnh (nếu có)
 * @param note         ghi chú giải thích khi content rỗng hoặc đã cắt
 */
public record AttachmentAnalysis(
        String name,
        String mimeType,
        String kind,
        String content,
        boolean usedFallback,
        String provider,
        String model,
        String note
) {
}