package com.bookstore.report;

/**
 * Độ mịn của nhóm theo thời gian. Client không gửi SQL {@code date_trunc} mà chỉ chọn
 * mức này, engine tự dựng biểu thức từ cột thời gian do dataset khai báo.
 */
public enum ReportGranularity {

    /** Không nhóm theo thời gian — chỉ gom theo các chiều khác. */
    NONE(null, "Không nhóm theo thời gian"),

    DAY("date_trunc('day', %s)", "Theo ngày"),
    WEEK("date_trunc('week', %s)", "Theo tuần"),
    MONTH("date_trunc('month', %s)", "Theo tháng"),
    QUARTER("date_trunc('quarter', %s)", "Theo quý"),
    YEAR("date_trunc('year', %s)", "Theo năm");

    private final String template;
    private final String label;

    ReportGranularity(String template, String label) {
        this.template = template;
        this.label = label;
    }

    /** Biểu thức SQL dựng từ cột thời gian; {@code null} với {@link #NONE}. */
    public String apply(String timeColumn) {
        return template == null ? null : template.formatted(timeColumn);
    }

    public String label() {
        return label;
    }

    public static ReportGranularity parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return NONE;
        }
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Độ mịn thời gian không hợp lệ: '" + raw
                    + "'. Chọn: DAY, WEEK, MONTH, QUARTER, YEAR hoặc NONE.");
        }
    }
}