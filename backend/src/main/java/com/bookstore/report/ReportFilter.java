package com.bookstore.report;

import java.util.List;

/**
 * Một điều kiện lọc của báo cáo.
 *
 * @param field    khoá trường, phải nằm trong whitelist của dataset
 * @param operator toán tử, xem {@link ReportOperator}
 * @param values   giá trị so sánh (số phần tử phải khớp {@link ReportOperator#arity()})
 */
public record ReportFilter(String field, String operator, List<String> values) {

    public ReportFilter {
        values = values == null ? List.of() : List.copyOf(values);
    }

    public ReportOperator parsedOperator() {
        return ReportOperator.parse(operator);
    }

    /** Câu trả lời "vì sao dòng này bị loại", trả về cho admin trong response. */
    public String describe() {
        ReportOperator op = parsedOperator();
        if (op == ReportOperator.IS_NULL) {
            return field + " trống";
        }
        if (op == ReportOperator.NOT_NULL) {
            return field + " có giá trị";
        }
        if (op == ReportOperator.IN || op == ReportOperator.NOT_IN) {
            return field + (op == ReportOperator.IN ? " thuộc " : " không thuộc ") + String.join(", ", values);
        }
        if (op == ReportOperator.BETWEEN) {
            return field + " từ " + (values.isEmpty() ? "?" : values.get(0)) + " đến "
                    + (values.size() < 2 ? "?" : values.get(1));
        }
        return field + " " + op.name().toLowerCase() + " " + String.join(", ", values);
    }
}