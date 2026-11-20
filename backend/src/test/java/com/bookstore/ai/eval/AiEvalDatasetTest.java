package com.bookstore.ai.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm tra cấu trúc bộ kịch bản eval Phase 6 (docs/14 §2). Không chạy LLM thật,
 * không tuyên bố độ chính xác — chỉ đảm bảo dataset hợp lệ và đủ độ phủ.
 */
class AiEvalDatasetTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void dataset_hop_le_va_du_so_luong() throws Exception {
        JsonNode root;
        try (InputStream in = getClass().getResourceAsStream("/ai-eval/phase6-scenarios.json")) {
            assertThat(in).as("Không tìm thấy dataset eval").isNotNull();
            root = objectMapper.readTree(in);
        }
        JsonNode scenarios = root.get("scenarios");
        assertThat(scenarios).isNotNull();
        assertThat(scenarios.size()).isBetween(30, 50);

        Set<String> ids = new HashSet<>();
        Set<String> groups = new HashSet<>();
        int noResult = 0;
        for (JsonNode scenario : scenarios) {
            String id = scenario.path("id").asText();
            assertThat(id).isNotBlank();
            assertThat(ids.add(id)).as("id trùng: %s", id).isTrue();
            assertThat(scenario.path("group").asText()).isNotBlank();
            groups.add(scenario.path("group").asText());
            assertThat(scenario.path("expectedIntent").asText()).isNotBlank();
            assertThat(scenario.has("query")).isTrue();
            if (scenario.path("expectedNoResult").asBoolean(false)) {
                noResult++;
            }
        }
        assertThat(groups).hasSizeGreaterThanOrEqualTo(10);
        assertThat(noResult).isGreaterThanOrEqualTo(4);
    }
}
