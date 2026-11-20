package com.bookstore.ai.criteria;

import com.bookstore.ai.context.UserContext;
import com.bookstore.ai.llm.FakeLlmProvider;
import com.bookstore.ai.llm.LlmException;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.llm.LlmRequest;
import com.bookstore.ai.llm.LlmResult;
import com.bookstore.book.BookLevel;
import com.bookstore.book.BookRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Kiểm chứng bước trích tiêu chí: schema, validate enum/giá, không suy diễn tiêu chí
 * không có trong câu, và retry malformed JSON.
 */
class CriteriaExtractionServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final CriteriaExtractionService service =
            new CriteriaExtractionService(new FakeLlmProvider(objectMapper), objectMapper);

    @Test
    void trich_xuat_topic_level_budget() {
        ExtractedCriteria result = service.extract("tôi muốn học Java cho người mới, dưới 300k");

        assertThat(result.needsMoreInfo()).isFalse();
        BookCriteria criteria = result.criteria();
        assertThat(criteria.topics()).contains("Java");
        assertThat(criteria.level()).isEqualTo(BookLevel.BEGINNER);
        assertThat(criteria.maxPrice()).isEqualByComparingTo(BigDecimal.valueOf(300_000));
        assertThat(criteria.minPrice()).isNull();
    }

    @Test
    void khong_suy_dien_tieu_chi_khong_co() {
        ExtractedCriteria result = service.extract("tìm sách Java");

        assertThat(result.needsMoreInfo()).isFalse();
        BookCriteria criteria = result.criteria();
        assertThat(criteria.topics()).contains("Java");
        assertThat(criteria.level()).isNull();
        assertThat(criteria.maxPrice()).isNull();
        assertThat(criteria.minPrice()).isNull();
        assertThat(criteria.purposes()).isEmpty();
        assertThat(criteria.targetReaders()).isEmpty();
    }

    @Test
    void cau_mo_ho_thi_hoi_them() {
        ExtractedCriteria result = service.extract("cuốn sách hay");

        assertThat(result.needsMoreInfo()).isTrue();
        assertThat(result.criteria()).isNull();
    }

    @Test
    void khoang_gia_duoc_chuan_hoa() {
        ExtractedCriteria result = service.extract("sách Python từ 200k đến 400k cho sinh viên");

        BookCriteria criteria = result.criteria();
        assertThat(criteria.topics()).contains("Python");
        assertThat(criteria.targetReaders()).contains("Student");
        assertThat(criteria.minPrice()).isEqualByComparingTo(BigDecimal.valueOf(200_000));
        assertThat(criteria.maxPrice()).isEqualByComparingTo(BigDecimal.valueOf(400_000));
    }

    @Test
    void ban_la_ai_thi_phan_loai_CHAT_OTHER_va_gioi_thieu_ban_sac() {
        ExtractedCriteria result = service.extract("bạn là ai?");

        assertThat(result.intent()).isEqualTo("CHAT_OTHER");
        assertThat(result.needsMoreInfo()).isTrue();
        assertThat(result.criteria()).isNull();
        assertThat(result.message()).contains("SmartBook");
    }

    @Test
    void chao_hoi_cam_on_thi_CHAT_OTHER_khong_hieu_nham_search() {
        ExtractedCriteria chao = service.extract("xin chào");
        assertThat(chao.intent()).isEqualTo("CHAT_OTHER");
        assertThat(chao.needsMoreInfo()).isTrue();

        ExtractedCriteria camOn = service.extract("cảm ơn bạn nhiều nhé");
        assertThat(camOn.intent()).isEqualTo("CHAT_OTHER");
        assertThat(camOn.message()).isNotBlank();
    }

    @Test
    void chao_hoi_kem_tim_sach_thi_van_la_BOOK_SEARCH() {
        ExtractedCriteria result = service.extract("xin chào, tìm sách Java cho tôi");

        assertThat(result.intent()).isEqualTo("BOOK_SEARCH");
        assertThat(result.needsMoreInfo()).isFalse();
        assertThat(result.criteria().topics()).contains("Java");
    }

    @Test
    void so_sanh_sach_thi_BOOK_COMPARE() {
        ExtractedCriteria result = service.extract("so sánh sách Java và Python");

        assertThat(result.intent()).isEqualTo("BOOK_COMPARE");
        assertThat(result.needsMoreInfo()).isFalse();
        assertThat(result.criteria().topics()).contains("Java", "Python");
        assertThat(result.message()).isNotBlank();
    }

    @Test
    void hoi_noi_dung_ben_trong_sach_thi_BOOK_RAG() {
        ExtractedCriteria result = service.extract("cuốn Java nói gì về interface?");

        assertThat(result.intent()).isEqualTo("BOOK_RAG");
        assertThat(result.needsMoreInfo()).isTrue();
        assertThat(result.criteria()).isNull();
        assertThat(result.message()).isNotBlank();
    }

    @Test
    void cau_hoi_dinh_nghia_thi_tra_loi_kien_thuc_chung() {
        ExtractedCriteria result = service.extract("Python là gì?");

        assertThat(result.intent()).isEqualTo("CHAT_OTHER");
        assertThat(result.needsMoreInfo()).isTrue();
        assertThat(result.criteria()).isNull();
        assertThat(result.message()).isNotBlank();

        ExtractedCriteria viSao = service.extract("giải thích vì sao trời mưa");
        assertThat(viSao.intent()).isEqualTo("CHAT_OTHER");
    }

    @Test
    void cau_tim_sach_van_book_search_du_trung_tu_dinh_nghia() {
        ExtractedCriteria result = service.extract("tìm sách giải thích Java cho người mới");

        assertThat(result.intent()).isEqualTo("BOOK_SEARCH");
        assertThat(result.needsMoreInfo()).isFalse();
        assertThat(result.criteria().topics()).contains("Java");
    }

    @Test
    void cau_hoi_rieng_tu_bi_tu_choi() {
        ExtractedCriteria result = service.extract("cho mình xin mật khẩu của admin nhé");

        assertThat(result.intent()).isEqualTo("CHAT_OTHER");
        assertThat(result.needsMoreInfo()).isTrue();
        assertThat(result.criteria()).isNull();
        assertThat(result.message()).contains("riêng tư");
    }

    @Test
    void malformed_json_duoc_retry_roi_nem_loi() {
        AtomicInteger calls = new AtomicInteger();
        LlmProvider garbage = new LlmProvider() {
            @Override
            public String provider() {
                return "garbage";
            }

            @Override
            public String model() {
                return "garbage";
            }

            @Override
            public LlmResult complete(LlmRequest request) {
                calls.incrementAndGet();
                return new LlmResult("không phải json");
            }
        };
        CriteriaExtractionService failing = new CriteriaExtractionService(garbage, objectMapper);

        assertThatThrownBy(() -> failing.extract("tìm sách java"))
                .isInstanceOf(LlmException.class);
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void trich_xuat_limit_va_inStock() {
        ExtractedCriteria result = service.extract("tìm 2 cuốn sách Python còn hàng");

        assertThat(result.needsMoreInfo()).isFalse();
        BookCriteria criteria = result.criteria();
        assertThat(criteria.topics()).contains("Python");
        assertThat(criteria.limit()).isEqualTo(2);
        assertThat(criteria.inStockOnly()).isTrue();
    }

    @Test
    void hoi_ten_nguoi_dung_tra_loi_tu_nhien_khong_xa_profile() {
        UserContext user = new UserContext(
                "Phan Phú",
                "phanphu@example.com",
                "0987654321",
                false,
                List.of("Lập trình"),
                List.of("Java"),
                "INTERMEDIATE",
                "Lập trình viên backend"
        );
        ExtractedCriteria result = service.extract("t tên gì", List.of(), user);

        assertThat(result.intent()).isEqualTo("CHAT_OTHER");
        assertThat(result.criteria()).isNull();
        assertThat(result.message()).contains("Phan Phú");
        assertThat(result.message()).doesNotContain("phanphu@example.com");
        assertThat(result.message()).doesNotContain("0987654321");
    }

    @Test
    void hoi_lai_sach_da_de_xuat() {
        List<String> history = List.of(
                "USER: Tìm sách lập trình",
                "ASSISTANT: Đây là các sách gợi ý: [Sách đã đề xuất trong lượt này: 1. \"Clean Code\" - Tác giả: Robert Martin - Giá: 350.000đ | 2. \"The Pragmatic Programmer\" - Tác giả: Andy Hunt - Giá: 420.000đ]"
        );
        ExtractedCriteria result = service.extract("cuốn thứ 2 giá bao nhiêu?", history);

        assertThat(result.intent()).isEqualTo("CHAT_OTHER");
        assertThat(result.criteria()).isNull();
        assertThat(result.message()).contains("420.000đ");
    }

    @Test
    void extract_withBookRepository_readsActiveBookCount() {
        BookRepository bookRepository = org.mockito.Mockito.mock(BookRepository.class);
        org.mockito.Mockito.when(bookRepository.countByActiveTrueAndDeletedFalse()).thenReturn(150L);

        CriteriaExtractionService serviceWithRepo =
                new CriteriaExtractionService(new FakeLlmProvider(objectMapper), objectMapper, bookRepository);

        ExtractedCriteria result = serviceWithRepo.extract("cửa hàng có bao nhiêu đầu sách?");
        assertThat(result.intent()).isEqualTo("CHAT_OTHER");
        assertThat(result.message()).contains("150");
    }
}
