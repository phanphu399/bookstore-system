package com.bookstore.document.chunking;

import com.bookstore.config.RagProperties;
import com.bookstore.document.extraction.ExtractedText;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chunk chia theo ký tự phải xác định (deterministic), giữ nguyên thứ tự trang,
 * không có chunk rỗng và không vượt ranh giới trang (docs/09 §2.5).
 */
class ChunkingServiceTest {

    private final ChunkingService service = new ChunkingService(new RagProperties(4, 0.5, 200, 20, 2000, 500, 60, true, 2));

    @Test
    void chunk_da_trang_giu_so_trang_chinh_xac() {
        ExtractedText extracted = new ExtractedText(3, List.of(
                repeat("page one content. ", 40),
                repeat("page two content. ", 30),
                repeat("page three content. ", 20)));

        List<TextChunk> chunks = service.chunk(extracted);

        assertThat(chunks).isNotEmpty();
        for (TextChunk chunk : chunks) {
            assertThat(chunk.pageNumber()).isBetween(1, 3);
            assertThat(chunk.content()).isNotBlank();
            assertThat(chunk.content().length()).isLessThanOrEqualTo(200);
        }
        int pages = (int) chunks.stream().map(TextChunk::pageNumber).distinct().count();
        assertThat(pages).isEqualTo(3);
    }

    @Test
    void chunk_deterministic_dat_nhieu_lan_bang_nhau() {
        ExtractedText first = new ExtractedText(2, List.of(repeat("data ", 60), repeat("data ", 60)));
        ExtractedText second = new ExtractedText(2, List.of(repeat("data ", 60), repeat("data ", 60)));

        List<TextChunk> a = service.chunk(first);
        List<TextChunk> b = service.chunk(second);

        assertThat(a).hasSameSizeAs(b);
        for (int i = 0; i < a.size(); i++) {
            assertThat(a.get(i).content()).isEqualTo(b.get(i).content());
            assertThat(a.get(i).pageNumber()).isEqualTo(b.get(i).pageNumber());
        }
    }

    @Test
    void trang_trong_bi_bo_qua_khong_tao_chunk() {
        ExtractedText extracted = new ExtractedText(3,
                List.of("", repeat("text about java. ", 40), " "));

        List<TextChunk> chunks = service.chunk(extracted);

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(chunk -> assertThat(chunk.pageNumber()).isEqualTo(2));
    }

    @Test
    void van_ban_ngan_hon_chunk_tao_1_chunk_khong_trang() {
        ExtractedText extracted = new ExtractedText(1, List.of("chỉ là một dòng ngắn"));

        assertThat(service.chunk(extracted)).hasSize(1);
    }

    private static String repeat(String unit, int times) {
        return unit.repeat(times);
    }
}