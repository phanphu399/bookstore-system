package com.bookstore.imports;

import java.util.Arrays;
import java.util.List;

/**
 * Một cột mà importer nhận, dùng cho ba việc: sinh file mẫu cho admin, ánh xạ
 * tiêu đề trong file admin gửi lên, và kiểm tra file đó có đủ cột bắt buộc không.
 *
 * <p>{@code aliases} là các tiêu đề khác cùng nghĩa mà admin thực tế hay dùng —
 * quan trọng vì file export của chính hệ thống và file mẫu cũ đều không trùng
 * đúng nhãn trong {@code label}. Không có alias thì những file đó bị từ chối ở
 * cấp file với lý do "thiếu cột bắt buộc", dù dữ liệu hoàn toàn hợp lệ.
 *
 * @param key      tên khoá nội bộ, cũng là tên trường JSON nếu admin gửi JSON
 * @param label    tiêu đề cột tiếng Việt — trùng với tiêu đề của nút Xuất CSV sẵn có
 * @param required bỏ trống cột này thì cả file bị từ chối, không phải từng dòng
 * @param aliases  tiêu đề thay thế được chấp nhận khi ánh xạ cột
 */
public record ImportColumn(String key, String label, boolean required, List<String> aliases) {

    public ImportColumn {
        aliases = List.copyOf(aliases == null ? List.of() : aliases);
    }

    public static ImportColumn required(String key, String label, String... aliases) {
        return new ImportColumn(key, label, true, Arrays.asList(aliases));
    }

    public static ImportColumn optional(String key, String label, String... aliases) {
        return new ImportColumn(key, label, false, Arrays.asList(aliases));
    }

    /** Tiêu đề này có khớp cột không (so khớp bỏ dấu, không phân biệt hoa thường). */
    public boolean matches(String normalizedHeader) {
        if (normalizeKey(key).equals(normalizedHeader) || normalizeKey(label).equals(normalizedHeader)) {
            return true;
        }
        for (String alias : aliases) {
            if (normalizeKey(alias).equals(normalizedHeader)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeKey(String text) {
        return ImportCellParser.normalizeHeader(text);
    }
}