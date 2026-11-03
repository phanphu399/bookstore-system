package com.bookstore.ai.advisor;

import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.llm.LlmRequest;
import com.bookstore.ai.llm.LlmResult;
import com.bookstore.book.dto.BookListResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm chứng streaming advisor: provider phát JSON theo từng mảnh, tầng advisor phải
 * phát dần đúng trường {@code message} qua {@code messageDelta} (độ trễ cảm nhận thấp)
 * mà kết quả parse cuối vẫn nguyên vẹn.
 */
class AdvisorStreamingTest {

    private static final String ADVISOR_JSON =
            "{\"message\":\"Xin chào bạn\",\"intent\":\"CHAT_OTHER\",\"criteria\":null,\"rankedBooks\":[]}";

    @Test
    void phat_dan_message_theo_tung_manh() {
        List<String> deltas = new ArrayList<>();
        AdvisorLlmService service = new AdvisorLlmService(
                new ChunkedProvider(chunksOf(ADVISOR_JSON, 7)), new ObjectMapper());

        AdvisorLlmService.AdvisorOutcome outcome = service.advisor(
                "bạn là ai", List.<BookListResponse>of(), 5, List.of(), null, "", null, deltas::add);

        assertThat(outcome.message()).isEqualTo("Xin chào bạn");
        assertThat(String.join("", deltas)).isEqualTo("Xin chào bạn");
        assertThat(deltas).hasSizeGreaterThan(1);
    }

    @Test
    void giai_ma_escape_va_chunk_cat_giua_unicode() {
        List<String> deltas = new ArrayList<>();
        AdvisorLlmService.MessageJsonExtractor extractor =
                new AdvisorLlmService.MessageJsonExtractor(deltas::add);

        // JSON có escape Unicode (\u0041 = 'A'), \n và \" — chunk sau cắt giữa mã Unicode.
        // accept() nhận buffer LUỸ KẾ (đúng như cách streamContent gọi).
        extractor.accept("{\"message\":\"a\\u0");
        extractor.accept("{\"message\":\"a\\u0041b\\n\\\"c\\\"\",\"intent\":\"X\"}");

        assertThat(String.join("", deltas)).isEqualTo("aAb\n\"c\"");
    }

    @Test
    void bo_qua_message_nam_trong_mang() {
        List<String> deltas = new ArrayList<>();
        AdvisorLlmService.MessageJsonExtractor extractor =
                new AdvisorLlmService.MessageJsonExtractor(deltas::add);

        extractor.accept("{\"reasons\":[\"a\",\"message\"],\"message\":\"thật\"}");

        assertThat(String.join("", deltas)).isEqualTo("thật");
    }

    private static List<String> chunksOf(String text, int size) {
        List<String> chunks = new ArrayList<>();
        for (int i = 0; i < text.length(); i += size) {
            chunks.add(text.substring(i, Math.min(i + size, text.length())));
        }
        return chunks;
    }

    /** Provider giả: phát JSON theo các mảnh cố định để mô phỏng streaming thật. */
    private static final class ChunkedProvider implements LlmProvider {
        private final List<String> chunks;

        ChunkedProvider(List<String> chunks) {
            this.chunks = chunks;
        }

        @Override
        public String provider() {
            return "stub";
        }

        @Override
        public String model() {
            return "stub-model";
        }

        @Override
        public LlmResult complete(LlmRequest request) {
            return new LlmResult(String.join("", chunks));
        }

        @Override
        public void stream(LlmRequest request, Consumer<String> onDelta) {
            for (String chunk : chunks) {
                onDelta.accept(chunk);
            }
        }
    }
}
