package com.bookstore.notification.dto;

/**
 * Một đoạn văn trả về cho trang quản trị (docs/17 §4).
 *
 * @param key         tên đoạn, dùng để ghép bản sửa khi lưu
 * @param label       nhãn tiếng Việt hiển thị cho admin
 * @param text        câu chữ đang dùng (mặc định hoặc bản admin đã sửa)
 * @param defaultText câu chữ mặc định trong code, để admin hoàn tác riêng đoạn này
 * @param required    có bắt buộc không khi lưu
 * @param edited      true = câu chữ này khác bản mặc định
 */
public record EmailTemplateBlockResponse(
        String key,
        String label,
        String text,
        String defaultText,
        boolean required,
        boolean edited) {
}
