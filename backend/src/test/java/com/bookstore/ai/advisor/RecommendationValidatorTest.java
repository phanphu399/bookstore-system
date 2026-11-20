package com.bookstore.ai.advisor;

import com.bookstore.book.dto.BookListResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guard chống hallucination: chỉ giữ bookId nằm trong candidates, không trùng,
 * clamp score, và fallback deterministic vẫn dùng sách thật.
 */
class RecommendationValidatorTest {

    private static final UUID ID_1 = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID ID_2 = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final UUID UNKNOWN = UUID.fromString("99999999-0000-0000-0000-000000009999");

    private BookListResponse book(UUID id, String title) {
        return new BookListResponse(id, title, "slug-" + id, null, BigDecimal.valueOf(100_000),
                10, true, null, BigDecimal.ZERO, 0, 2024, null, null, null, Instant.now());
    }

    @Test
    void loai_book_id_bia_va_trung_lap() {
        List<BookListResponse> candidates = List.of(book(ID_1, "A"), book(ID_2, "B"));
        List<RankingResult.RankedBook> ranked = List.of(
                new RankingResult.RankedBook(UNKNOWN.toString(), 0.9, List.of("bịa")),
                new RankingResult.RankedBook(ID_1.toString(), 0.8, List.of("ổn")),
                new RankingResult.RankedBook(ID_1.toString(), 0.7, List.of("trùng")),
                new RankingResult.RankedBook(ID_2.toString(), 1.5, List.of("ok")));

        List<AiRecommendation> result = RecommendationValidator.validate(ranked, candidates, 5);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).book().id()).isEqualTo(ID_1);
        assertThat(result.get(1).book().id()).isEqualTo(ID_2);
        assertThat(result.get(1).score()).isEqualTo(1.0);
    }

    @Test
    void toan_bo_id_khong_hop_le_tra_rong() {
        List<BookListResponse> candidates = List.of(book(ID_1, "A"));
        List<RankingResult.RankedBook> ranked = List.of(
                new RankingResult.RankedBook(UNKNOWN.toString(), 0.9, List.of("bịa")),
                new RankingResult.RankedBook("không-phải-uuid", 0.5, List.of()));

        assertThat(RecommendationValidator.validate(ranked, candidates, 5)).isEmpty();
    }

    @Test
    void gioi_han_so_luong_va_cat_ly_do() {
        List<BookListResponse> candidates = List.of(book(ID_1, "A"), book(ID_2, "B"));
        List<RankingResult.RankedBook> ranked = List.of(
                new RankingResult.RankedBook(ID_1.toString(), 0.9,
                        List.of("r1", "r2", "r3", "r4")),
                new RankingResult.RankedBook(ID_2.toString(), 0.5, List.of()));

        List<AiRecommendation> result = RecommendationValidator.validate(ranked, candidates, 1);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).reasons()).containsExactly("r1", "r2", "r3");
    }

    @Test
    void fallback_top_candidates_dung_du_lieu_that() {
        List<BookListResponse> candidates = List.of(book(ID_1, "A"), book(ID_2, "B"));

        List<AiRecommendation> result = RecommendationValidator.topCandidates(candidates, 1);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).book().id()).isEqualTo(ID_1);
        assertThat(result.get(0).score()).isNull();
    }
}
