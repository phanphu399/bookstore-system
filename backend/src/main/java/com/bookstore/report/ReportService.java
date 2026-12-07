package com.bookstore.report;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.report.dto.ReportQueryRequest;
import com.bookstore.report.dto.ReportResponse;
import com.bookstore.report.dto.ReportResponse.AppliedFilter;
import com.bookstore.report.dto.ReportResponse.Column;
import com.bookstore.report.dto.ReportResponse.Comparison;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.ColumnMapRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Bộ máy báo cáo: nhận cấu hình báo cáo từ UI, dựng SQL từ whitelist của dataset và
 * trả về bảng + tổng + chuỗi thời gian + so sánh kỳ trước.
 *
 * <p>Ba nguyên tắc giữ cho toàn bộ engine:
 * <ul>
 *   <li>Client không bao giờ gửi SQL hay tên cột thật — chỉ gửi khoá đã khai báo trong
 *       {@link ReportDataset}. Mọi giá trị đều bind qua {@code ?}.
 *   <li>Một dataset = một mức hạt dữ liệu, nên phép cộng tiền không bao giờ nhân đôi.
 *   <li>Mọi truy vấn đều có cặp mốc thời gian (khoảng hiện tại và kỳ liền trước) được
 *       chốt từ cùng một {@link Instant}, nếu không phần trăm tăng trưởng sẽ nhảy số
 *       khi đơn vừa phát sinh giữa chừng hai lần truy vấn.
 * </ul>
 */
@Service
public class ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);

    /** Số dòng tối đa một lần gọi — chặn admin kéo cả bảng 5.000 dòng về trình duyệt. */
    private static final int MAX_LIMIT = 2000;

    /** Số điểm chuỗi thời gian tối đa; dữ liệu dày hơn sẽ bị gom thêm để biểu đồ vẫn đọc được. */
    private static final int MAX_SERIES_POINTS = 400;

    /** Khoảng thời gian tối đa của một báo cáo (khoảng 5 năm). */
    private static final long MAX_RANGE_DAYS = 1831;

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ReportRegistry registry;
    private final NamedParameterJdbcTemplate jdbc;

    public ReportService(ReportRegistry registry, NamedParameterJdbcTemplate jdbc) {
        this.registry = registry;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public ReportResponse query(ReportQueryRequest request) {
        return query(request, MAX_LIMIT);
    }

    /**
     * Chạy báo cáo với trần số dòng do caller quy định.
     *
     * <p>Màn hình dùng {@link #MAX_LIMIT} để không kéo cả bảng lớn về trình duyệt; xuất
     * file thì cần nhiều hơn nên truyền trần riêng, nhưng vẫn có trần cứng.
     */
    @Transactional(readOnly = true)
    public ReportResponse query(ReportQueryRequest request, int maxRows) {
        ReportDataset dataset = registry.require(request.dataset());
        Instant anchor = dataset.comparisonAnchor();

        Plan plan = plan(dataset, request);
        Instant from = request.from().atStartOfDay(ZONE).toInstant();
        Instant toExclusive = request.to().plusDays(1).atStartOfDay(ZONE).toInstant();
        if (!from.isBefore(toExclusive)) {
            throw new BadRequestException("Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc.");
        }
        // Chặn khoảng quá dài: truy vấn quét tối đa 5 năm là đủ cho mọi báo cáo quản trị.
        if (ChronoUnit.DAYS.between(request.from(), request.to()) > MAX_RANGE_DAYS) {
            throw new BadRequestException("Khoảng thời gian tối đa " + (MAX_RANGE_DAYS / 30)
                    + " tháng để giữ báo cáo chạy nhanh.");
        }

        int limit = request.limitOrDefault();
        if (limit < 1) {
            throw new BadRequestException("Số dòng phải từ 1 trở lên.");
        }
        limit = Math.min(limit, maxRows);
        // Lấy dư một dòng để biết bảng có bị cắt hay không, rồi mới cắt trong Java.
        Sql sql = rowsSql(dataset, plan, from, toExclusive, limit + 1);

        List<Map<String, Object>> raw = jdbc.query(sql.text(), sql.params(), new ColumnMapRowMapper());
        boolean truncated = raw.size() > limit;
        if (truncated) {
            raw = raw.subList(0, limit);
            log.warn("Báo cáo {} bị cắt còn {} dòng", dataset.key(), limit);
        }
        List<Map<String, Object>> rows = raw.stream().map(r -> normaliseRow(r, plan)).toList();

        Map<String, Object> totals = totalsOf(dataset, plan, from, toExclusive);
        List<Map<String, Object>> series = plan.granularity() == ReportGranularity.NONE
                ? List.of()
                : seriesOf(dataset, plan, from, toExclusive);
        List<Comparison> comparison = request.compareRequested() && dataset.supportsComparison()
                ? compare(dataset, plan, from, toExclusive)
                : List.of();

        log.info("Báo cáo {} {} -> {}: {} dòng (chiều={}, chỉ số={})",
                dataset.key(), request.from(), request.to(), rows.size(),
                plan.dimensions().size(), plan.metrics().size());

        return new ReportResponse(dataset.key(), dataset.label(), plan.granularity(),
                request.from(), request.to(), plan.columns(), rows, totals, series, comparison,
                plan.appliedFilters(), anchor, truncated);
    }

    // ------------------------------------------------------------------ kế hoạch

    /** Kế hoạch đã kiểm tra: chiều/chỉ số/trường lọc đều phải nằm trong whitelist. */
    record Plan(List<ReportDimension> dimensions, List<ReportMetric> metrics,
                ReportGranularity granularity, String sortMetric, boolean sortDesc,
                Map<String, ReportFilterField> filterFields, List<AppliedFilterGroup> filterGroups) {

        List<Column> columns() {
            List<Column> columns = new ArrayList<>();
            if (granularity != ReportGranularity.NONE) {
                columns.add(ReportResponse.Column.dimension("bucket", "Kỳ", ReportFieldType.DATE));
            }
            for (ReportDimension dimension : dimensions) {
                columns.add(Column.dimension(dimension.key(), dimension.label(), dimension.type()));
            }
            for (ReportMetric metric : metrics) {
                columns.add(Column.metric(metric.key(), metric.label(), metric.format()));
            }
            return columns;
        }

        /** Danh sách phẳng các điều kiện đã kiểm tra, dùng cho response. */
        List<AppliedFilter> appliedFilters() {
            return filterGroups.stream().flatMap(group -> group.filters().stream()).toList();
        }
    }

    /**
     * Một nhóm điều kiện đã kiểm tra. Các nhóm luôn nối bằng AND; bên trong nhóm là AND
     * hoặc OR tuỳ {@link ReportFilterGroup#normalised()}.
     */
    record AppliedFilterGroup(String operator, List<AppliedFilter> filters) {
    }

    private Plan plan(ReportDataset dataset, ReportQueryRequest request) {
        ReportGranularity granularity = ReportGranularity.parse(request.granularity());

        Map<String, ReportDimension> dimensionByKey = new LinkedHashMap<>();
        for (ReportDimension dimension : dataset.dimensions()) {
            dimensionByKey.put(dimension.key(), dimension);
        }
        List<ReportDimension> dimensions = new ArrayList<>();
        Set<String> seenDimensions = new LinkedHashSet<>();
        for (String key : request.dimensionsOrEmpty()) {
            ReportDimension dimension = dimensionByKey.get(key);
            if (dimension == null) {
                throw new BadRequestException("Bộ dữ liệu '" + dataset.key() + "' không có chiều '"
                        + key + "'. Chiều hợp lệ: " + String.join(", ", dimensionByKey.keySet()));
            }
            if (seenDimensions.add(key)) {
                dimensions.add(dimension);
            }
        }
        if (dimensions.isEmpty() && granularity == ReportGranularity.NONE) {
            dimensions.addAll(dataset.defaultDimensions());
        }

        Map<String, ReportMetric> metricByKey = new LinkedHashMap<>();
        for (ReportMetric metric : dataset.metrics()) {
            metricByKey.put(metric.key(), metric);
        }
        List<ReportMetric> metrics = new ArrayList<>();
        Set<String> seenMetrics = new LinkedHashSet<>();
        for (String key : request.metricsOrEmpty()) {
            ReportMetric metric = metricByKey.get(key);
            if (metric == null) {
                throw new BadRequestException("Bộ dữ liệu '" + dataset.key() + "' không có chỉ số '"
                        + key + "'. Chỉ số hợp lệ: " + String.join(", ", metricByKey.keySet()));
            }
            if (seenMetrics.add(key)) {
                metrics.add(metric);
            }
        }
        if (metrics.isEmpty()) {
            metrics.addAll(dataset.defaultMetrics());
        }
        if (metrics.isEmpty()) {
            throw new BadRequestException("Bộ dữ liệu '" + dataset.key() + "' chưa khai báo chỉ số nào.");
        }

        Map<String, ReportFilterField> filterFields = new LinkedHashMap<>();
        for (ReportFilterField field : dataset.filterFields()) {
            filterFields.put(field.key(), field);
        }
        for (ReportDimension dimension : dataset.dimensions()) {
            filterFields.putIfAbsent(dimension.key(), ReportFilterField.from(dimension));
        }

        List<AppliedFilterGroup> groups = new ArrayList<>();
        // "filters" kiểu cũ tương đương đúng một nhóm AND, nên client cũ không cần đổi.
        if (!request.filtersOrEmpty().isEmpty()) {
            groups.add(new AppliedFilterGroup("AND",
                    validateFilters(request.filtersOrEmpty(), filterFields)));
        }
        for (ReportFilterGroup group : request.filterGroupsOrEmpty()) {
            if (group.isEmpty()) {
                continue;
            }
            String operator = group.normalised();
            if (!operator.equals("AND") && !operator.equals("OR")) {
                throw new BadRequestException("Nhóm điều kiện chỉ nối bằng AND hoặc OR, nhận được '"
                        + group.operator() + "'.");
            }
            groups.add(new AppliedFilterGroup(operator, validateFilters(group.filters(), filterFields)));
        }

        String sortMetric = request.sortMetric();
        if (sortMetric != null && !sortMetric.isBlank() && !metricByKey.containsKey(sortMetric)) {
            throw new BadRequestException("Không sắp xếp theo chỉ số '" + sortMetric + "'.");
        }
        return new Plan(dimensions, metrics, granularity, sortMetric, request.sortDescRequested(),
                filterFields, groups);
    }

    /** Kiểm tra một nhóm điều kiện: trường phải trong whitelist, số giá trị phải khớp toán tử. */
    private List<AppliedFilter> validateFilters(List<ReportFilter> filters,
                                                Map<String, ReportFilterField> filterFields) {
        List<AppliedFilter> applied = new ArrayList<>();
        for (ReportFilter filter : filters) {
            ReportFilterField field = filterFields.get(filter.field());
            if (field == null) {
                throw new BadRequestException("Không lọc được theo '" + filter.field()
                        + "'. Trường hợp lệ: " + String.join(", ", filterFields.keySet()));
            }
            ReportOperator operator = filter.parsedOperator();
            if (operator.arity() >= 0 && filter.values().size() != operator.arity()) {
                throw new BadRequestException("Bộ lọc '" + field.label() + "' với toán tử "
                        + operator + " cần đúng " + operator.arity() + " giá trị.");
            }
            if ((operator == ReportOperator.IN || operator == ReportOperator.NOT_IN) && filter.values().isEmpty()) {
                throw new BadRequestException("Bộ lọc '" + field.label() + "' cần ít nhất một giá trị.");
            }
            if ((operator == ReportOperator.CONTAINS || operator == ReportOperator.STARTS_WITH)
                    && field.type() != ReportFieldType.STRING) {
                throw new BadRequestException("Chỉ lọc chứa được cho trường dạng chữ, không áp dụng cho '"
                        + field.label() + "'.");
            }
            applied.add(new AppliedFilter(field.key(), field.label(), operator.name(), filter.values(),
                    filter.describe()));
        }
        return applied;
    }

    // ------------------------------------------------------------------ dựng SQL

    record Sql(String text, MapSqlParameterSource params) {
    }

    private Sql rowsSql(ReportDataset dataset, Plan plan, Instant from, Instant toExclusive, int limit) {
        StringBuilder select = new StringBuilder("SELECT ");
        int selectedColumns = 0;
        if (plan.granularity() != ReportGranularity.NONE) {
            select.append(plan.granularity().apply(dataset.timeColumn())).append(" AS ").append(alias("bucket")).append(", ");
            selectedColumns++;
        }
        for (ReportDimension dimension : plan.dimensions()) {
            select.append(dimension.sql()).append(" AS ").append(alias(dimension.key())).append(", ");
            selectedColumns++;
        }
        for (ReportMetric metric : plan.metrics()) {
            select.append(metric.sql()).append(" AS ").append(alias(metric.key())).append(", ");
        }
        select.setLength(select.length() - 2);

        Sql where = whereSql(dataset, plan, from, toExclusive);
        StringBuilder text = new StringBuilder(select)
                .append(" FROM ").append(dataset.fromClause())
                .append(" WHERE ").append(where.text());
        if (selectedColumns > 0) {
            // GROUP BY theo số thứ tự cột, không theo bí danh: bí danh như "status" trùng
            // tên cột thật của bảng nên PostgreSQL báo "column reference is ambiguous".
            text.append(" GROUP BY ").append(IntStream.rangeClosed(1, selectedColumns)
                    .mapToObj(String::valueOf)
                    .collect(Collectors.joining(", ")));
        }
        text.append(" ORDER BY ").append(orderBy(plan, plan.dimensions()))
                .append(" LIMIT ").append(limit);
        return new Sql(text.toString(), where.params());
    }

    private String orderBy(Plan plan, List<ReportDimension> dimensions) {
        if (plan.sortMetric() != null && !plan.sortMetric().isBlank()) {
            return alias(plan.sortMetric()) + (plan.sortDesc() ? " DESC" : " ASC");
        }
        if (plan.granularity() != ReportGranularity.NONE) {
            return alias("bucket") + " DESC"
                    + (dimensions.isEmpty() ? "" : ", " + alias(dimensions.get(0).key()) + " ASC");
        }
        if (!dimensions.isEmpty()) {
            // Sắp theo chiều đầu tiên để nhóm cùng giá trị nằm cạnh nhau, đọc bảng dễ hơn.
            return alias(dimensions.get(0).key()) + " ASC";
        }
        return alias(plan.metrics().get(0).key()) + (plan.sortDesc() ? " DESC" : " ASC");
    }

    private Sql whereSql(ReportDataset dataset, Plan plan, Instant from, Instant toExclusive) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        // Driver PostgreSQL không setObject() được Instant nên phải chuyển sang Timestamp.
        params.addValue("reportFrom", java.sql.Timestamp.from(from));
        params.addValue("reportTo", java.sql.Timestamp.from(toExclusive));

        List<String> conditions = new ArrayList<>();
        conditions.add("(" + dataset.timeColumn() + " >= :reportFrom AND " + dataset.timeColumn() + " < :reportTo)");
        // Điều kiện cố định của dataset (vd. loại bản ghi đã xoá mềm) đứng trước các bộ
        // lọc của người dùng để luôn được áp dụng, kể cả khi không có bộ lọc nào.
        String baseFilter = dataset.baseFilter();
        if (baseFilter != null && !baseFilter.isBlank()) {
            conditions.add("(" + baseFilter + ")");
        }

        int index = 0;
        for (AppliedFilterGroup group : plan.filterGroups()) {
            List<String> parts = new ArrayList<>();
            for (AppliedFilter filter : group.filters()) {
                ReportFilterField field = plan.filterFields().get(filter.field());
                ReportOperator operator = ReportOperator.parse(filter.operator());
                // Tiền tố tham số theo cả nhóm lẫn vị trí điều kiện: hai điều kiện khác
                // nhóm có thể trùng tên trường mà vẫn phải bind giá trị riêng.
                String prefix = "f" + (++index) + "_";
                parts.add(operator.toSql(field.sql(), filter.values().size(), prefix));
                for (int i = 0; i < filter.values().size(); i++) {
                    params.addValue(prefix + i, coerce(field.type(), filter.values().get(i)));
                }
            }
            if (!parts.isEmpty()) {
                conditions.add("(" + String.join(" " + group.operator() + " ", parts) + ")");
            }
        }
        return new Sql(String.join(" AND ", conditions), params);
    }

    private static Object coerce(ReportFieldType type, String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return "";
        }
        try {
            return switch (type) {
                case NUMBER -> new BigDecimal(value);
                case BOOLEAN -> Boolean.parseBoolean(value)
                        || "1".equals(value) || "co".equalsIgnoreCase(value) || "yes".equalsIgnoreCase(value);
                case DATE -> java.sql.Timestamp.from(LocalDate.parse(value).atStartOfDay(ZONE).toInstant());
                case STRING -> value;
            };
        } catch (NumberFormatException | java.time.format.DateTimeParseException ex) {
            throw new BadRequestException("Giá trị '" + raw + "' không đúng kiểu dữ liệu mong đợi ("
                    + type.name().toLowerCase() + ").");
        }
    }

    private Map<String, Object> totalsOf(ReportDataset dataset, Plan plan, Instant from, Instant toExclusive) {
        StringBuilder select = new StringBuilder("SELECT ");
        for (ReportMetric metric : plan.metrics()) {
            select.append(metric.sql()).append(" AS ").append(alias(metric.key())).append(", ");
        }
        select.setLength(select.length() - 2);
        Sql where = whereSql(dataset, plan, from, toExclusive);
        List<Map<String, Object>> rows = jdbc.query(select + " FROM " + dataset.fromClause()
                + " WHERE " + where.text(), where.params(), new ColumnMapRowMapper());
        Map<String, Object> totals = new LinkedHashMap<>();
        plan.metrics().forEach(metric -> totals.put(metric.key(), null));
        if (!rows.isEmpty()) {
            totals.putAll(rows.get(0));
        }
        return totals;
    }

    private List<Map<String, Object>> seriesOf(ReportDataset dataset, Plan plan, Instant from, Instant toExclusive) {
        StringBuilder select = new StringBuilder("SELECT ")
                .append(plan.granularity().apply(dataset.timeColumn())).append(" AS ").append(alias("bucket")).append(", ");
        for (ReportMetric metric : plan.metrics()) {
            select.append(metric.sql()).append(" AS ").append(alias(metric.key())).append(", ");
        }
        select.setLength(select.length() - 2);

        Sql where = whereSql(dataset, plan, from, toExclusive);
        // Lấy MỚI NHẤT trước rồi mới đảo chiều: LIMIT ... ASC + giữ phần đầu sẽ cắt
        // đúng các điểm gần nhất đi, khiến biểu đồ thiếu mốc mới nhất trong khi
        // totals vẫn tính đủ khoảng (chart ≠ tổng).
        List<Map<String, Object>> raw = jdbc.query(select + " FROM " + dataset.fromClause()
                        + " WHERE " + where.text() + " GROUP BY 1 ORDER BY 1 DESC LIMIT "
                        + (MAX_SERIES_POINTS + 1),
                where.params(), new ColumnMapRowMapper());
        boolean dropped = raw.size() > MAX_SERIES_POINTS;
        if (dropped) {
            raw = new ArrayList<>(raw.subList(0, MAX_SERIES_POINTS));
            log.warn("Chuỗi thời gian của dataset {} dài hơn {} điểm, đã bỏ các điểm cũ nhất "
                    + "(giữ {} điểm gần nhất)", dataset.key(), MAX_SERIES_POINTS, MAX_SERIES_POINTS);
        }
        raw = new ArrayList<>(raw);
        Collections.reverse(raw);
        return raw.stream().map(row -> {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("bucket", asText(row.get("bucket")));
            for (ReportMetric metric : plan.metrics()) {
                point.put(metric.key(), row.get(metric.key()));
            }
            return point;
        }).toList();
    }

    private List<Comparison> compare(ReportDataset dataset, Plan plan, Instant from, Instant toExclusive) {
        // from..to là khoảng inclusive nên toExclusive đã là ngày kế tiếp: số ngày của
        // kỳ = toExclusive - from (không trừ thêm 1, nếu không kỳ 1 ngày sẽ thành 0 ngày
        // và kỳ trước bị rỗng).
        long days = ChronoUnit.DAYS.between(
                LocalDateTime.ofInstant(from, ZONE).toLocalDate(),
                LocalDateTime.ofInstant(toExclusive, ZONE).toLocalDate());
        if (days < 1) {
            days = 1;
        }
        Instant prevTo = from;
        Instant prevFrom = prevTo.minus(days, ChronoUnit.DAYS);

        Map<String, Object> current = totalsOf(dataset, plan, from, toExclusive);
        Map<String, Object> previous = totalsOf(dataset, plan, prevFrom, prevTo);

        List<Comparison> result = new ArrayList<>();
        for (ReportMetric metric : plan.metrics()) {
            BigDecimal now = ReportMetric.toDecimal(current.get(metric.key()));
            BigDecimal before = ReportMetric.toDecimal(previous.get(metric.key()));
            result.add(new Comparison(metric.key(), metric.label(), metric.format(),
                    zero(now), zero(before), changePercent(now, before)));
        }
        return result;
    }

    // ------------------------------------------------------------------ tiện ích

    private Map<String, Object> normaliseRow(Map<String, Object> row, Plan plan) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (plan.granularity() != ReportGranularity.NONE && row.containsKey("bucket")) {
            result.put("bucket", asText(row.get("bucket")));
        }
        for (ReportDimension dimension : plan.dimensions()) {
            result.put(dimension.key(), row.get(dimension.key()));
        }
        for (ReportMetric metric : plan.metrics()) {
            result.put(metric.key(), row.get(metric.key()));
        }
        return result;
    }

    /**
     * Bí danh cột phải đặt trong ngoặc kép: PostgreSQL hạ chữ thường mọi định danh không
     * nhận ngoặc kép, nên {@code AS netRevenue} sẽ thành {@code netrevenue} và key camelCase
     * trả về từ JDBC không khớp với tên client yêu cầu.
     */
    private static String alias(String key) {
        return '"' + key + '"';
    }

    private static String asText(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate().toString();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate().toString();
        }
        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime.toLocalDate().toString();
        }
        if (value instanceof Instant instant) {
            return instant.atZone(ZONE).toLocalDate().toString();
        }
        if (value instanceof LocalDate localDate) {
            return localDate.toString();
        }
        return value.toString();
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /** % thay đổi; null khi kỳ trước bằng 0 vì tăng từ 0 lên dương không định nghĩa được. */
    static BigDecimal changePercent(BigDecimal current, BigDecimal previous) {
        if (current == null || previous == null || previous.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return current.subtract(previous)
                .multiply(BigDecimal.valueOf(100))
                .divide(previous, 1, RoundingMode.HALF_UP);
    }
}