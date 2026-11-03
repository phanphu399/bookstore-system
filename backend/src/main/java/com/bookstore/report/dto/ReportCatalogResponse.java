package com.bookstore.report.dto;

import com.bookstore.report.ReportDataset;
import com.bookstore.report.ReportFieldType;

import java.util.List;

/** Mô tả dataset để UI dựng bộ chọn, không cần biết trước danh sách chiều/chỉ số. */
public record ReportCatalogResponse(List<Dataset> datasets) {

    public static ReportCatalogResponse of(List<ReportDataset> all) {
        return new ReportCatalogResponse(all.stream().map(Dataset::of).toList());
    }

    public record Dataset(
            String key,
            String label,
            String description,
            String grainNote,
            List<Option> dimensions,
            List<Option> metrics,
            List<Option> filters,
            List<String> defaultDimensions,
            List<String> defaultMetrics) {

        public record Option(String key, String label, String format, ReportFieldType type) {

            static Option of(com.bookstore.report.ReportDimension dimension) {
                return new Option(dimension.key(), dimension.label(), null, dimension.type());
            }

            static Option of(com.bookstore.report.ReportMetric metric) {
                return new Option(metric.key(), metric.label(), metric.format(), ReportFieldType.NUMBER);
            }

            static Option of(com.bookstore.report.ReportFilterField field) {
                return new Option(field.key(), field.label(), null, field.type());
            }
        }

        static Dataset of(ReportDataset dataset) {
            return new Dataset(
                    dataset.key(),
                    dataset.label(),
                    dataset.description(),
                    String.join(" ", dataset.grainNotes()),
                    dataset.dimensions().stream().map(Option::of).toList(),
                    dataset.metrics().stream().map(Option::of).toList(),
                    dataset.filterFields().stream().map(Option::of).toList(),
                    dataset.defaultDimensions().stream().map(com.bookstore.report.ReportDimension::key).toList(),
                    dataset.defaultMetrics().stream().map(com.bookstore.report.ReportMetric::key).toList());
        }
    }
}