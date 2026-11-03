package com.bookstore.ai;

import com.bookstore.ai.llm.LlmException;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.llm.LlmRequest;
import com.bookstore.ai.llm.LlmResult;
import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * LLM advisor không khả dụng → advisor không sập, trả lời an toàn (không bịa)
 * và đánh dấu usedFallback (docs/08 §9, NFR AI-enhancement).
 */
@TestPropertySource(properties = "ai.llm.provider=test-fail-extraction")
class AiAdvisorExtractionFailureIT extends AbstractIntegrationTest {

    @TestConfiguration
    static class FailingProviderConfig {
        @Bean
        LlmProvider failingExtractionProvider() {
            return new LlmProvider() {
                @Override
                public String provider() {
                    return "test-fail-extraction";
                }

                @Override
                public String model() {
                    return "test";
                }

                @Override
                public LlmResult complete(LlmRequest request) {
                    throw new LlmException("LLM giả lập không khả dụng.");
                }
            };
        }
    }

    @Test
    void llm_loi_thi_tra_loi_an_toan() {
        String token = registerAndGetToken(uniqueEmail("aiex"), "Test@123456", "AI Fail");

        ResponseEntity<String> response = post("/api/ai/search",
                Map.of("query", "tìm sách Java cho người mới"), token);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("usedFallback").asBoolean()).isTrue();
        assertThat(body.get("fallbackReason").asText()).isEqualTo("ADVISOR_LLM_FAILED");
        assertThat(body.get("message").asText()).isNotBlank();
        // Không bịa: mọi sách trả về (nếu có) đều là sách thật trong DB.
        for (JsonNode recommendation : body.get("recommendations")) {
            assertThat(recommendation.get("book").get("id").asText()).isNotBlank();
            assertThat(recommendation.get("book").get("price")).isNotNull();
        }
    }
}
