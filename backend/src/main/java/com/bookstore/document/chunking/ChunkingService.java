package com.bookstore.document.chunking;

import com.bookstore.config.RagProperties;
import com.bookstore.document.extraction.ExtractedText;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Chia văn bản thành chunk theo ký tự — thuần tuý, xác định (deterministic),
 * không phụ thuộc mô hình embedding (docs/09-rag-design.md §2.5).
 *
 * <p>Mỗi trang được chia độc lập (chunk không vượt qua ranh giới trang để giữ
 * {@code page_number} chính xác cho trích dẫn). Cỡ chunk mặc định 1200 ký tự,
 * overlap 150 (tham số từ {@link RagProperties}).
 */
@Service
public class ChunkingService {

    private final int chunkSize;
    private final int step;

    public ChunkingService(RagProperties properties) {
        this.chunkSize = properties.chunkSize();
        int overlap = Math.min(properties.chunkOverlap(), chunkSize - 1);
        this.step = Math.max(1, chunkSize - overlap);
    }

    public List<TextChunk> chunk(ExtractedText extracted) {
        List<TextChunk> chunks = new ArrayList<>();
        for (int page = 1; page <= extracted.pageCount(); page++) {
            String text = extracted.page(page).text();
            if (text == null || text.strip().isEmpty()) {
                continue;
            }
            chunks.addAll(chunkText(text, page));
        }
        return chunks;
    }

    /** Chia một đoạn văn bản liên tục (mô tả sách…) thành chunk — đều gắn trang {@code 1}. */
    public List<TextChunk> chunkText(String text) {
        return chunkText(text, 1);
    }

    private List<TextChunk> chunkText(String text, int page) {
        List<TextChunk> chunks = new ArrayList<>();
        if (text == null || text.strip().isEmpty()) {
            return chunks;
        }
        for (String piece : chunkPage(text)) {
            if (!piece.isBlank()) {
                chunks.add(new TextChunk(page, piece));
            }
        }
        return chunks;
    }

    private List<String> chunkPage(String text) {
        List<String> chunks = new ArrayList<>();
        int length = text.length();
        int start = 0;
        while (start < length) {
            int end = Math.min(length, start + chunkSize);
            if (end < length) {
                int sentence = sentenceBoundary(text, start + chunkSize / 2, end);
                if (sentence > start + chunkSize / 2) {
                    end = sentence;
                } else {
                    int whitespace = lastBoundary(text, start + chunkSize / 2, end);
                    if (whitespace > start + chunkSize / 2) {
                        end = whitespace;
                    }
                }
            }
            chunks.add(text.substring(start, end));
            start += step;
        }
        return chunks;
    }

    /**
     * Cắt tại cuối câu gần nhất trong [lo, hi): sau dấu chấm/!/?/;/: hoặc hết dòng (không cắt
     * giữa câu). Duyệt từ cuối lên để lấy ranh giới cuối cùng trong cửa sổ. Trả -1 nếu không có.
     */
    private static int sentenceBoundary(String text, int lo, int hi) {
        for (int idx = hi - 1; idx >= lo; idx--) {
            char c = text.charAt(idx);
            if (c == '\n') {
                return idx + 1;
            }
            boolean terminator = c == '.' || c == '!' || c == '?' || c == ';' || c == ':'
                    || c == '”' || c == '"';
            if (terminator && (idx + 1 >= hi || Character.isWhitespace(text.charAt(idx + 1)))) {
                return idx + 1;
            }
        }
        return -1;
    }

    /** Vị trí xuất hiện ký tự trắng/xuống dòng gần nhất trong [lo, hi) để cắt mềm. */
    private static int lastBoundary(String text, int lo, int hi) {
        int idx = hi - 1;
        while (idx >= lo) {
            char c = text.charAt(idx);
            if (Character.isWhitespace(c)) {
                return idx;
            }
            idx--;
        }
        return -1;
    }
}