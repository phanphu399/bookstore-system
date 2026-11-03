package com.bookstore.document.extraction;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Trích xuất văn bản từ tệp chữ thuần (.txt/.md), giải mã UTF-8. Toàn bộ nội dung gom
 * vào một "trang" duy nhất.
 */
@Component
public class PlainTextExtractor {

    public ExtractedText extract(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new DocumentExtractionException("Tệp văn bản rỗng.");
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }
        return new ExtractedText(1, List.of(text.strip()));
    }
}
