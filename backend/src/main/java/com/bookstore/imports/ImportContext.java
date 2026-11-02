package com.bookstore.imports;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Trạng thái dùng trong một lần import: dòng đang xử lý, lỗi đã gặp, ghi chú và
 * các khoá đã thấy trong chính file đó.
 *
 * <p>Cố tình <b>không</b> lưu trạng thái này vào field của importer: các importer là
 * bean singleton dùng lại cho mọi request, giữ "tên đã thấy" ở đó sẽ khiến lần
 * import sau báo trùng oan những dòng hoàn toàn hợp lệ.
 */
public final class ImportContext {

    private final List<ImportRowError> errors = new java.util.ArrayList<>();
    private final Set<String> notes = new LinkedHashSet<>();
    private final Map<String, Set<String>> seenKeys = new LinkedHashMap<>();
    private final Map<String, Object> state = new LinkedHashMap<>();
    private int currentRow;
    /** Vị trí lỗi tại lúc bắt đầu dòng hiện tại, để tách lỗi của dòng này khỏi dòng trước. */
    private int rowErrorMark;

    public void beginRow(int rowNumber) {
        this.currentRow = rowNumber;
        this.rowErrorMark = errors.size();
    }

    /** Số dòng đang xử lý, tính theo file (dòng tiêu đề là dòng 1). */
    public int currentRow() {
        return currentRow;
    }

    /** Ghi một lỗi của dòng hiện tại; importer có thể ghi nhiều lỗi cho cùng một dòng. */
    public void error(String field, String message) {
        errorAt(currentRow, field, message);
    }

    /**
     * Ghi lỗi cho một dòng bất kỳ, dùng khi lỗi chỉ lộ ra sau khi đã xử lý các dòng
     * phía sau — ví dụ danh mục cha tên trong đợt hai. Nếu dùng {@link #error} ở
     * trường hợp này, lỗi sẽ bị gán nhầm sang dòng đang xử lý gần nhất.
     */
    public void errorAt(int rowNumber, String field, String message) {
        errors.add(new ImportRowError(rowNumber, field, message));
    }

    /** Ghi chú để báo admin (ví dụ "đã tự tạo tác giả Nguyễn Văn A"). */
    public void note(String message) {
        notes.add(message);
    }

    public List<ImportRowError> errors() {
        return List.copyOf(errors);
    }

    /** Ghi chú theo thứ tự phát sinh, để admin đọc kết quả "đã tự tạo ..." như một câu. */
    public List<String> notes() {
        return List.copyOf(notes);
    }

    /** Còn lỗi nào của bất kỳ dòng nào không — dùng để kết luận cả lần import. */
    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    /**
     * Riêng dòng đang xử lý có lỗi không.
     *
     * <p>Phải dùng hàm này chứ không dùng {@link #hasErrors()} để quyết định "dòng này
     * có hỏng không": lỗi của dòng trước vẫn nằm trong danh sách, nên {@code hasErrors()}
     * sẽ trả {@code true} cho mọi dòng sau và khiến hệ thống bỏ sạch các dòng hợp lệ.
     */
    public boolean hasRowErrors() {
        return errors.size() > rowErrorMark;
    }

    /**
     * Lấy (và tạo nếu chưa) tập khoá đã thấy trong file cho một "giỏ" — dùng để bắt
     * trùng ngay trong file (hai dòng cùng ISBN) thay vì đợi tới lúc ghi DB.
     */
    public Set<String> seen(String bucket) {
        return seenKeys.computeIfAbsent(bucket, key -> new LinkedHashSet<>());
    }

    /**
     * Khoá đã thấy, không tạo mới: dùng cho trường hợp cần so sánh mà không muốn
     * làm bẩn giỏ (ví dụ khóa không bắt buộc, để trống thì không tính là trùng).
     */
    public Set<String> peekSeen(String bucket) {
        return seenKeys.getOrDefault(bucket, Set.of());
    }

    /**
     * Bảng bộ nhớ tạm của một lần import, cho phần dữ liệu phức tạp hơn chuỗi
     * (ví dụ danh mục cần giữ tên danh mục cha chờ gán ở đợt hai). Cũng sống theo
     * request nên không rò sang lần import sau.
     */
    @SuppressWarnings("unchecked")
    public <V> Map<String, V> state(String bucket) {
        return (Map<String, V>) state.computeIfAbsent(bucket, key -> new LinkedHashMap<String, Object>());
    }
}