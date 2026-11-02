package com.bookstore.imports;

import java.util.List;

/**
 * Kết quả một lần import, trả về cho admin để hiển thị ngay trên dialog.
 *
 * <p>Import không cố tất cả hoặc không cả: dòng hợp lệ thì ghi, dòng sai thì bỏ và
 * liệt kê lỗi. Nhờ vậy admin không phải sửa lại cả file chỉ vì một dòng gõ sai.
 *
 * @param resource       khoá tài nguyên, vd {@code books}
 * @param displayName    tên tiếng Việt để hiện trên thông báo, vd "Sách"
 * @param totalRows      số dòng dữ liệu trong file (không tính dòng tiêu đề)
 * @param imported       số dòng đã ghi thành công
 * @param skipped        số dòng bị bỏ vì trùng hoặc sai dữ liệu
 * @param createdRelated các tác giả/NXB/danh mục được tự tạo để gắn cho dòng sách
 * @param errors         lỗi chi tiết theo từng dòng
 */
public record ImportResultResponse(
        String resource,
        String displayName,
        int totalRows,
        int imported,
        int skipped,
        List<String> createdRelated,
        List<ImportRowError> errors) {

    public static ImportResultResponse of(CatalogImporter importer, int totalRows, int imported,
                                          ImportContext ctx) {
        List<ImportRowError> errors = ctx.errors();
        return new ImportResultResponse(
                importer.resource(),
                importer.displayName(),
                totalRows,
                imported,
                totalRows - imported,
                List.copyOf(ctx.notes()),
                errors);
    }
}