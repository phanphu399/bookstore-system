package com.bookstore.report.dto;

import com.bookstore.report.ReportFilter;
import com.bookstore.report.ReportFilterGroup;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * Yêu cầu chạy một báo cáo.
 *
 * <p>Client chỉ gửi <b>tên khoá</b> của dataset/chiều/chỉ số. Mọi biểu thức SQL do
 * backend định nghĩa, nên không có đường để client ép truy vấn tuỳ ý.
 *
 * @param dataset     khoá dataset, ví dụ {@code sales}
 * @param from        ngày bắt đầu (inclusive, theo giờ Việt Nam)
 * @param to          ngày kết thúc (inclusive — engine tự cộng 1 ngày khi bound)
 * @param granularity độ mịn nhóm theo thời gian, xem {@code ReportGranularity}
 * @param dimensions  các chiều cần gom nhóm
 * @param metrics     các chỉ số cần tính
 * @param filters     điều kiện lọc đơn giản, tất cả nối bằng AND
 * @param filterGroups nhóm điều kiện nối bằng AND/OR; các nhóm nối với nhau bằng AND.
 *                    Dùng khi cần điều kiện "A hoặc B" nhưng vẫn phải kèm điều kiện khác
 * @param sortMetric  khoá chỉ số để sắp xếp; rỗng thì sắp theo chiều đầu tiên
 * @param sortDesc    sắp xếp giảm dần (mặc định có)
 * @param compare     có tính % so sánh với kỳ liền trước hay không
 * @param limit       số dòng tối đa (1..2000)
 */
public record ReportQueryRequest(
        @NotBlank(message = "Chưa chọn bộ dữ liệu") String dataset,
        @NotNull(message = "Chưa chọn ngày bắt đầu") LocalDate from,
        @NotNull(message = "Chưa chọn ngày kết thúc") LocalDate to,
        String granularity,
        @Size(max = 6, message = "Mỗi báo cáo chỉ gom tối đa 6 chiều") List<String> dimensions,
        @Size(min = 1, max = 8, message = "Chọn từ 1 đến 8 chỉ số") List<String> metrics,
        @Size(max = 12, message = "Tối đa 12 điều kiện lọc") List<ReportFilter> filters,
        @Size(max = 6, message = "Tối đa 6 nhóm điều kiện lọc") List<ReportFilterGroup> filterGroups,
        String sortMetric,
        Boolean sortDesc,
        Boolean compare,
        Integer limit) {

    public List<String> dimensionsOrEmpty() {
        return dimensions == null ? List.of() : dimensions;
    }

    public List<String> metricsOrEmpty() {
        return metrics == null ? List.of() : metrics;
    }

    public List<ReportFilter> filtersOrEmpty() {
        return filters == null ? List.of() : filters;
    }

    public List<ReportFilterGroup> filterGroupsOrEmpty() {
        return filterGroups == null ? List.of() : filterGroups;
    }

    public boolean compareRequested() {
        return Boolean.TRUE.equals(compare);
    }

    public boolean sortDescRequested() {
        return sortDesc == null || sortDesc;
    }

    public int limitOrDefault() {
        return limit == null ? 2000 : limit;
    }
}