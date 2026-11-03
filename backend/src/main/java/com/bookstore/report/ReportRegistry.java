package com.bookstore.report;

import com.bookstore.common.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Danh mục dataset. UI gọi endpoint này để tự dựng bộ chọn chiều/chỉ số/bộ lọc, nên
 * thêm dataset mới không cần sửa frontend.
 */
@Component
public class ReportRegistry {

    private final Map<String, ReportDataset> datasets = new LinkedHashMap<>();

    public ReportRegistry(List<ReportDataset> datasetBeans) {
        for (ReportDataset dataset : datasetBeans) {
            if (datasets.put(dataset.key(), dataset) != null) {
                throw new IllegalStateException("Trùng khoá dataset thống kê: " + dataset.key());
            }
        }
    }

    public ReportDataset require(String key) {
        ReportDataset dataset = key == null ? null : datasets.get(key);
        if (dataset == null) {
            throw new BadRequestException("Không có bộ dữ liệu thống kê '" + key
                    + "'. Hiện có: " + String.join(", ", datasets.keySet()));
        }
        return dataset;
    }

    public List<ReportDataset> all() {
        return List.copyOf(datasets.values());
    }
}