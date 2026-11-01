package com.bookstore.notification.dto;

import com.bookstore.notification.EmailTemplateVariable;

import java.time.Instant;
import java.util.List;

/**
 * Một template email trả về cho trang quản trị (docs/17 §4).
 *
 * <p>Thiết kế HTML nằm trong code và không sửa được từ web, nên response chỉ trả về
 * câu chữ của các đoạn văn để admin soạn thảo.
 *
 * @param source    {@code DEFAULT} = dùng câu chữ mặc định, {@code OVERRIDE} = admin đã sửa
 * @param blocks    các đoạn văn, đúng thứ tự hiển thị trong email
 * @param variables danh sách biến hợp lệ kèm nhãn + giá trị mẫu (dùng chèn nhanh & xem thử)
 */
public record EmailTemplateResponse(
        String key,
        String displayName,
        String description,
        String subject,
        String source,
        List<EmailTemplateBlockResponse> blocks,
        List<EmailTemplateVariable> variables,
        Instant updatedAt) {

    public static final String SOURCE_DEFAULT = "DEFAULT";
    public static final String SOURCE_OVERRIDE = "OVERRIDE";
}
