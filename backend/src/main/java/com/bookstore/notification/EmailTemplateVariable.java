package com.bookstore.notification;

/**
 * Một biến (placeholder) có thể dùng trong template email.
 *
 * @param name     tên biến, dùng trong HTML theo cú pháp <code>{{name}}</code>
 * @param label    nhãn tiếng Việt hiển thị cho admin khi soạn template
 * @param example  giá trị mẫu dùng cho xem thử / gửi thử
 * @param rawHtml  true nếu giá trị là HTML dựng sẵn từ hệ thống (vd: danh sách sách
 *                 trong đơn hàng) — khi đó không escape HTML
 */
public record EmailTemplateVariable(String name, String label, String example, boolean rawHtml) {

    public static EmailTemplateVariable text(String name, String label, String example) {
        return new EmailTemplateVariable(name, label, example, false);
    }

    /** Biến chứa HTML dựng sẵn, admin không nhét giá trị mẫu vào (xem thử sẽ rỗng). */
    public static EmailTemplateVariable rawHtml(String name, String label) {
        return new EmailTemplateVariable(name, label, "", true);
    }
}
