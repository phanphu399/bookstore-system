package com.bookstore.imports;

import java.util.Map;

/**
 * Một dòng dữ liệu đã đọc được, đã ánh xạ về khoá cột nội bộ.
 *
 * @param rowNumber số dòng trong file, tính cả dòng tiêu đề (tiêu đề = 1)
 * @param values    giá trị theo {@link ImportColumn#key()}; ô thiếu thì không có khoá
 * @param raw       nguyên bản theo tên cột như admin nhìn thấy trong file, phục vụ
 *                  thông báo lỗi dễ hiểu
 */
public record ImportDataRow(int rowNumber, Map<String, String> values, Map<String, String> raw) {

    /** Giá trị đã dọn khoảng trắng; trả null nếu cột không có hoặc ô trống. */
    public String get(String key) {
        String value = values.get(key);
        return ImportCellParser.trim(value);
    }

    public boolean has(String key) {
        return !ImportCellParser.isBlank(values.get(key));
    }

    /** Tên cột như hiện trong file, dùng để ghép vào thông báo lỗi. */
    public String labelOf(String key) {
        return raw.getOrDefault(key, key);
    }
}