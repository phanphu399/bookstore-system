package com.bookstore.imports;

import java.util.List;
import java.util.Map;

/**
 * Một tài nguyên danh mục biết tự đọc file import của nó.
 *
 * <p>Phần đọc file (CSV/Excel/JSON) và phần báo lỗi theo dòng do
 * {@link CatalogImportService} lo chung; mỗi importer chỉ lo: biết cột nào của
 * mình, đọc giá trị ra kiểu gì, và ghi vào DB bằng service sẵn có.
 *
 * <p>Các importer được đăng ký dưới dạng bean {@code @Component} nên Spring tự
 * tiêm hết vào service, không cần sửa danh sách khi thêm tài nguyên mới.
 */
public interface CatalogImporter {

    /** Khoá dùng trong URL và trong kết quả trả về, vd {@code books}. */
    String resource();

    /** Tên tiếng Việt để hiện cho admin, vd "Sách". */
    String displayName();

    /** Cột mà importer này nhận, theo thứ tự sẽ xuất ra file mẫu. */
    List<ImportColumn> columns();

    /**
     * Ghi một dòng. Gặp lỗi thì ghi vào {@code ctx} bằng {@link ImportContext#error}
     * và trả về false — dòng đó bị bỏ, các dòng khác vẫn chạy tiếp.
     *
     * @return true nếu dòng đã ghi vào DB
     */
    boolean importRow(ImportDataRow row, ImportContext ctx);

    /**
     * Xử lý nốt sau khi hết dòng, dành cho bước phụ không làm được khi đang duyệt.
     *
     * <p>Ví dụ danh mục: cột "Danh mục cha" có thể trỏ tới một danh mục nằm
     * <i>sau</i> trong cùng file, nên phải tạo hết danh mục trước rồi mới gán cha.
     */
    default void finish(ImportContext ctx) {
    }
}