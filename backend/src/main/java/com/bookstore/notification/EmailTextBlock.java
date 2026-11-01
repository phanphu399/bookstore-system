package com.bookstore.notification;

/**
 * Một đoạn văn trong email — phần admin sửa được trên web.
 *
 * <p>Thiết kế email (khung, màu, bảng) nằm cố định trong file HTML trong code; những gì admin
 * chỉnh được là *chữ* trong từng đoạn văn. Mỗi đoạn văn được khai báo ở {@link EmailTemplateKey#blocks()}
 * và được đặt vào khung HTML qua chỗ giữ chỗ {@code {{b.<key>}}}.
 *
 * <p>Trong nội dung đoạn văn vẫn dùng được biến thật của email, ví dụ
 * {@code Xin chào {{recipientName}},} — biến được {@link EmailTemplateRenderer} escape trước khi chèn.
 * Riêng các biến chứa HTML dựng sẵn (vd {@code items}) thì không dùng trong đoạn văn được.
 *
 * @param key         tên đoạn văn, dùng làm chỗ giữ chỗ {@code {{b.<key>}}} trong file HTML
 * @param label       nhãn tiếng Việt hiển thị cho admin
 * @param defaultText câu chữ mặc định trong code, dùng khi admin chưa sửa hoặc đã khôi phục
 * @param required    true = không cho để trống khi lưu (tiêu đề, lời chào, đoạn thông báo chính)
 */
public record EmailTextBlock(String key, String label, String defaultText, boolean required) {

    public static EmailTextBlock of(String key, String label, String defaultText) {
        return new EmailTextBlock(key, label, defaultText, true);
    }

    /** Đoạn văn phụ (ghi chú, chữ ký) — admin xoá hết thì đoạn đó không hiển thị trong email. */
    public static EmailTextBlock optional(String key, String label, String defaultText) {
        return new EmailTextBlock(key, label, defaultText, false);
    }
}
