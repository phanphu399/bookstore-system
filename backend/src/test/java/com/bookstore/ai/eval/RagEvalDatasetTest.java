package com.bookstore.ai.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm tra cấu trúc bộ kịch bản eval Phase 7 (RAG) — docs/14 §2. Không chạy LLM thật,
 * chỉ đảm bảo dataset hợp lệ, id duy nhất, đủ độ phủ (có trường hợp no-context, refusal).
 */
class RagEvalDatasetTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void dataset_hop_le_va_du_do_phu() throws Exception {
        JsonNode root;
        try (InputStream in = getClass().getResourceAsStream("/ai-eval/phase7-rag-scenarios.json")) {
            assertThat(in).as("Không tìm thấy dataset eval RAG").isNotNull();
            root = objectMapper.readTree(in);
        }
        JsonNode scenarios = root.get("scenarios");
        assertThat(scenarios).isNotNull();
        assertThat(scenarios.size()).isBetween(30, 50);

        Set<String> ids = new HashSet<>();
        Set<String> groups = new HashSet<>();
        int noContext = 0;
        int refusal = 0;
        for (JsonNode scenario : scenarios) {
            String id = scenario.path("id").asText();
            assertThat(id).isNotBlank();
            assertThat(ids.add(id)).as("id trùng: %s", id).isTrue();
            assertThat(scenario.path("group").asText()).isNotBlank();
            groups.add(scenario.path("group").asText());
            assertThat(scenario.has("query")).isTrue();
            boolean edgeCase = scenario.path("expectedNoContext").asBoolean(false)
                    || scenario.path("expectedRefusal").asBoolean(false);
            if (!edgeCase) {
                assertThat(scenario.path("query").asText()).as("query rỗng: %s", id).isNotBlank();
            }
            if (scenario.path("expectedNoContext").asBoolean(false)) {
                noContext++;
            }
            if (scenario.path("expectedRefusal").asBoolean(false)) {
                refusal++;
            }
            JsonNode expectedSources = scenario.get("expectedSourceDocuments");
            if (expectedSources != null) {
                assertThat(expectedSources.isArray()).isTrue();
                expectedSources.forEach(source -> assertThat(source.asText()).isNotBlank());
            }
        }
        assertThat(groups).hasSizeGreaterThanOrEqualTo(8);
        assertThat(noContext).isGreaterThanOrEqualTo(6);
        assertThat(refusal).isGreaterThanOrEqualTo(4);
    }
}