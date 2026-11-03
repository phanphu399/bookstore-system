package com.bookstore.report;

import java.time.Instant;
import java.util.List;

/**
 * Tập dữ liệu phân tích: mỗi dataset gom một mức hạt dữ liệu (đơn hàng, dòng đơn,
 * sách, khách hàng, đánh giá, lượt tìm kiếm) và khai báo trước những chiều/chỉ số
 * mà admin được phép dùng.
 *
 * <p>Nguyên tắc quan trọng: mọi đoạn SQL chỉ được viết trong dataset, client chỉ gửi
 * tên khoá. Nhờ vậy endpoint không thể bị ép chạy câu lệnh tuỳ ý, và tên cột hiển thị
 * trên UI luôn khớp với tên cột thật trong CSDL.
 *
 * <p>Vì mỗi dataset chỉ gom một mức hạt, tiền ở cấp đơn (tổng thanh toán, chiết khấu,
 * phí vận chuyển) và tiền ở cấp dòng (tiền hàng) không bao giờ bị cộng nhầm vào cùng
 * một phép tổng.
 */
public interface ReportDataset {

    String key();

    String label();

    String description();

    /** Cột thời gian dùng cho khoảng `from`/`to` và cho nhóm theo mốc thời gian. */
    String timeColumn();

    /** Mệnh đề {@code FROM} kèm các {@code JOIN} cần thiết (không kèm mệnh đề {@code WHERE}). */
    String fromClause();

    /**
     * Điều kiện cố định của dataset, luôn được áp dụng (không phải lọc tuỳ chọn của
     * người dùng). Dùng cho loại bản ghi mà người dùng không bao giờ nên thấy trong báo
     * cáo — ví dụ {@code deleted = false}: đây là quy tắc nghiệp vụ của bảng, không phải
     * tuỳ chọn hiển thị, nên không để client tắt được.
     *
     * <p>Chỉ nhận SQL tĩnh viết trong dataset, không nhận giá trị từ request.
     */
    default String baseFilter() {
        return null;
    }

    List<ReportDimension> dimensions();

    List<ReportMetric> metrics();

    /** Trường được phép lọc — mặc định gộp luôn các chiều phân tích. */
    List<ReportFilterField> filterFields();

    default List<ReportMetric> defaultMetrics() {
        return metrics().isEmpty() ? List.of() : List.of(metrics().get(0));
    }

    default List<ReportDimension> defaultDimensions() {
        return List.of();
    }

    /**
 * Ghi chú về mức hạt dữ liệu của dataset, hiển thị trên UI để admin hiểu số liệu đang
 * gom theo đơn hay theo dòng sản phẩm.
 */
    default List<String> grainNotes() {
        return List.of();
    }

    /** Tổng hợp tiền theo một mức hạt: dùng cho tổng và cho so sánh kỳ. */
    default boolean supportsComparison() {
        return true;
    }

    /**
     * Thời điểm chốt dữ liệu để so sánh kỳ trước khi chạy hai lần truy vấn; mặc định
     * là thời điểm gọi API.
     */
    default Instant comparisonAnchor() {
        return Instant.now();
    }
}