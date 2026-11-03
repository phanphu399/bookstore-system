package com.bookstore.ai.llm;

import java.util.function.Consumer;

/**
 * Cổng giao tiếp LLM (docs/08 §1.4). Bọc Spring AI ChatModel để đổi provider
 * chỉ bằng config ({@code ai.llm.provider}). Mọi lỗi mạng/parse được ném dưới
 * dạng {@link LlmException} để tầng advisor xử lý fallback.
 */
public interface LlmProvider {

    /** Tên provider đang dùng (vd: {@code fake}, {@code openai}). */
    String provider();

    /** Model đang dùng (vd: {@code gpt-4o-mini}). */
    String model();

    /**
     * Gọi LLM một lượt (system + user prompt).
     *
     * @throws LlmException khi provider lỗi, timeout hoặc không cấu hình được.
     */
    LlmResult complete(LlmRequest request);

    /**
     * Gọi LLM một lượt và PHÁT DẦN nội dung qua {@code onDelta} (độ trễ cảm nhận thấp).
     *
     * <p>Mặc định (provider chưa hỗ trợ streaming thật): gọi {@link #complete} rồi phát
     * toàn bộ nội dung trong MỘT lần — hành vi không đổi, tầng trên vẫn nhận đủ dữ liệu
     * nên không có rủi ro hồi quy. Provider có streaming thật (OpenAI/Gemini) override
     * để phát từng mảnh nhỏ khi model sinh chữ.
     *
     * @throws LlmException tương tự {@link #complete}.
     */
    default void stream(LlmRequest request, Consumer<String> onDelta) {
        LlmResult result = complete(request);
        if (onDelta != null && result != null && result.content() != null && !result.content().isEmpty()) {
            onDelta.accept(result.content());
        }
    }
}
