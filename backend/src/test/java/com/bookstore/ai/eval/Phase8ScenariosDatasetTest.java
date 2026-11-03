package com.bookstore.ai.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiem tra cau truc dataset Phase 8 (docs/phase8 D, docs/14). Chi validate cau truc,
 * khong chay LLM, khong khang dinh do chinh xac. Dataset hop le + du do phu.
 */
class Phase8ScenariosDatasetTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void dataset_hop_le_va_du_so_luong() throws Exception {
        JsonNode root;
        try (InputStream in = getClass().getResourceAsStream("/ai-eval/phase8-scenarios.json")) {
            assertThat(in).as("Khong tim thay dataset eval Phase 8").isNotNull();
            root = objectMapper.readTree(in);
        }
        JsonNode scenarios = root.path("scenarios");
        assertThat(scenarios.isArray()).isTrue();
        assertThat(scenarios.size()).as("Phase8: 30-50 case theo plan").isBetween(30, 55);

        Set<String> ids = new HashSet<>();
        Set<String> groups = new HashSet<>();
        int advices = 0, rags = 0;
        int noContext = 0, refusal = 0, noResult = 0;
        for (JsonNode scenario : scenarios) {
            String id = scenario.path("id").asText();
            assertThat(id).isNotBlank();
            assertThat(ids.add(id)).as("id trung: %s", id).isTrue();
            assertThat(scenario.path("group").asText()).isNotBlank();
            groups.add(scenario.path("group").asText());
            String endpoint = scenario.path("endpoint").asText();
            assertThat(endpoint).isIn("ADVICE", "RAG");
            if ("ADVICE".equals(endpoint)) {
                advices++;
            } else {
                rags++;
            }
            if (scenario.path("expectedNoContext").asBoolean(false)) {
                noContext++;
            }
            if (scenario.path("expectedRefusal").asBoolean(false)) {
                refusal++;
            }
            if (scenario.path("expectedNoResult").asBoolean(false)
                    || scenario.path("expectedNoContext").asBoolean(false)) {
                noResult++;
            }
        }
        assertThat(groups.size()).isGreaterThanOrEqualTo(12);
        assertThat(advices).isGreaterThanOrEqualTo(20);
        assertThat(rags).isGreaterThanOrEqualTo(20);
        assertThat(noContext).isGreaterThanOrEqualTo(6);
        assertThat(refusal).isGreaterThanOrEqualTo(4);
        assertThat(noResult).isGreaterThanOrEqualTo(15);
    }
}
