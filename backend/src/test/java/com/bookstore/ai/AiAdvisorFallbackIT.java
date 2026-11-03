package com.bookstore.ai;

import com.bookstore.ai.llm.FakeLlmProvider;
import com.bookstore.ai.llm.LlmException;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.llm.LlmRequest;
import com.bookstore.ai.llm.LlmResult;
import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * LLM advisor (gộp) lỗi sau khi đã có candidates → advisor phải fallback deterministic và
 * trả sách thật, không bịa dữ liệu (docs/08 §9).
 */
@TestPropertySource(properties = "ai.llm.provider=test-fail-ranking")
class AiAdvisorFallbackIT extends AbstractIntegrationTest {

    @TestConfiguration
    static class FailingProviderConfig {
        @Bean
        LlmProvider failingRankingProvider(ObjectMapper objectMapper) {
            FakeLlmProvider delegate = new FakeLlmProvider(objectMapper);
            return new LlmProvider() {
                @Override
                public String provider() {
                    return "test-fail-ranking";
                }

                @Override
                public String model() {
                    return "test";
                }

                @Override
                public LlmResult complete(LlmRequest request) {
                    if (request.systemPrompt().contains(AiPromptTemplates.TASK_ADVISOR)) {
                        throw new LlmException("LLM advisor giả lập lỗi.");
                    }
                    return delegate.complete(request);
                }
            };
        }
    }

    @Test
    void xep_hang_loi_thi_fallback_sach_that() {
        String token = registerAndGetToken(uniqueEmail("aifb"), "Test@123456", "AI Fallback");

        ResponseEntity<String> response = post("/api/ai/search",
                Map.of("query", "tôi muốn học Java cho người mới"), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("usedFallback").asBoolean()).isTrue();
        assertThat(body.get("fallbackReason").asText()).isEqualTo("ADVISOR_LLM_FAILED");
        assertThat(body.get("recommendations")).isNotEmpty();
        assertThat(body.get("message").asText()).contains("Không thể tạo giải thích AI");
        for (JsonNode recommendation : body.get("recommendations")) {
            assertThat(recommendation.get("book").get("id").asText()).isNotBlank();
            assertThat(recommendation.get("book").get("price")).isNotNull();
        }
    }
}
