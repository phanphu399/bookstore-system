package com.bookstore.imports;

import java.util.List;

/**
 * Bảng dữ liệu đọc ra từ file: tiêu đề cột nguyên bản theo đúng tên admin nhìn
 * thấy, kèm các dòng dữ liệu.
 */
public record ImportTable(List<String> headers, List<RawRow> rows) {

    /** @param rowNumber số dòng trong file, dòng tiêu đề là 1 */
    public record RawRow(int rowNumber, List<String> cells) {
    }
}