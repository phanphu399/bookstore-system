package com.bookstore.ai.llm;

import com.bookstore.ai.prompt.AiPromptTemplates;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * FakeLlmProvider xử lý TASK:RAG_ANSWER trả JSON đúng schema và trích dẫn chunk điểm cao nhất.
 */
class FakeLlmRagTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final FakeLlmProvider provider = new FakeLlmProvider(objectMapper);

    private final UUID documentId = UUID.randomUUID();

    @Test
    void tra_cau_tra_loi_va_trich_nguon_tu_context() throws Exception {
        String contextJson = """
                {"chunks":[
                  {"documentId":"%s","bookId":"%s","page":2,"chunkIndex":1,
                   "text":"Redis can be used as a distributed cache."},
                  {"documentId":"%s","bookId":"%s","page":1,"chunkIndex":0,
                   "text":"An in-memory data structure store called Redis."}
                ]}
                """.formatted(documentId, UUID.randomUUID(), documentId, UUID.randomUUID());

        String userPrompt = AiPromptTemplates.ragAnswerUser("What is redis?", contextJson);
        LlmResult result = provider.complete(new LlmRequest(AiPromptTemplates.ragAnswerSystem(), userPrompt, true));

        JsonNode root = objectMapper.readTree(result.content());
        assertThat(root.path("answer").asText()).isNotBlank();
        assertThat(root.path("citedSources").isArray()).isTrue();
        assertThat(root.path("citedSources").size()).isGreaterThanOrEqualTo(1);
        JsonNode source = root.path("citedSources").get(0);
        assertThat(source.path("documentId").asText()).isEqualTo(documentId.toString());
        // Fake chọn chunk đầu tiên có page=2 chunkIndex=1
        assertThat(source.path("page").asInt()).isEqualTo(2);
        assertThat(source.path("chunkIndex").asInt()).isEqualTo(1);
    }

    @Test
    void context_rong_tra_answer_rong_khong_loi() throws Exception {
        String userPrompt = AiPromptTemplates.ragAnswerUser("question", "{\"chunks\":[]}");
        LlmResult result = provider.complete(new LlmRequest(AiPromptTemplates.ragAnswerSystem(), userPrompt, true));

        JsonNode root = objectMapper.readTree(result.content());
        assertThat(root.path("answer").asText()).isEmpty();
        assertThat(root.path("citedSources")).isEmpty();
    }
}