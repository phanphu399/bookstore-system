package com.bookstore.report;

import java.util.List;
import java.util.Locale;

/**
 * Một nhóm điều kiện lọc được nối bằng {@code AND} hoặc {@code OR}.
 *
 * <p>Cần nhóm vì điều kiện lọc thực tế không phải lúc nào cũng là một chuỗi AND thuần:
 * "COD <b>hoặc</b> chuyển khoản" là một nhóm OR nằm trong chuỗi AND với các điều kiện
 * khác. Nếu ép tất cả thành AND, admin sẽ không lọc được những câu hỏi như vậy.
 *
 * <p>Các nhóm luôn nối với nhau bằng {@code AND}: đúng một nhóm "hoặc" được đặt ở đâu
 * trong danh sách điều kiện, nên cách diễn đạt này không mập mờ như toán tử nhúng trong
 * từng điều kiện.
 *
 * @param operator {@code AND} (mặc định) hoặc {@code OR}
 * @param filters  các điều kiện trong nhóm
 */
public record ReportFilterGroup(String operator, List<ReportFilter> filters) {

    public ReportFilterGroup {
        filters = filters == null ? List.of() : List.copyOf(filters);
    }

    /** Nhóm rỗng không có tác dụng gì, nên không sinh mệnh đề nào. */
    public boolean isEmpty() {
        return filters.isEmpty();
    }

    public boolean usesOr() {
        return "OR".equals(normalised());
    }

    public String normalised() {
        return operator == null ? "AND" : operator.trim().toUpperCase(Locale.ROOT);
    }

    /** Bỏ khoảng trắng và viết hoa để client gửi "and"/"Or"/" or " cũng chạy được. */
    public static ReportFilterGroup and(List<ReportFilter> filters) {
        return new ReportFilterGroup("AND", filters);
    }
}