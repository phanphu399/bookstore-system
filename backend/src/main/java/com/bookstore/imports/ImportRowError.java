package com.bookstore.imports;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Một lỗi của đúng một dòng trong file admin gửi lên.
 *
 * @param row    số dòng trong file, tính cả dòng tiêu đề (tiêu đề = 1) để admin
 *               tìm đúng chỗ trong Excel mà không phải đếm tay
 * @param field  tên cột hoặc khoá trường, vd {@code price}
 * @param message lý do bằng tiếng Việt, vd "Giá phải >= 0"
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ImportRowError(int row, String field, String message) {
}