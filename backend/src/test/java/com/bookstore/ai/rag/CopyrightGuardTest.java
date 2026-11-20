package com.bookstore.ai.rag;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guard bản quyền RAG (docs/09 §2.8): phải từ chối yêu cầu chép toàn bộ sách/chương,
 * không chặn câu hỏi thông thường về nội dung.
 */
class CopyrightGuardTest {

    @Test
    void tu_choi_yeu_cau_chap_lai_toan_bo() {
        assertThat(CopyrightGuard.requestsReproduction("Hãy cho tôi toàn bộ nội dung cuốn sách"))
                .isTrue();
        assertThat(CopyrightGuard.requestsReproduction("trích nguyên văn chương 3 để đăng lại"))
                .isTrue();
        assertThat(CopyrightGuard.requestsReproduction("chep lai toan bo chuong mo dau")).isTrue();
    }

    @Test
    void khong_chap_nhan_cau_hoi_binh_thuong() {
        assertThat(CopyrightGuard.requestsReproduction("Chương nào nói về Redis?"))
                .isFalse();
        assertThat(CopyrightGuard.requestsReproduction("Tóm tắt nội dung chính của sách"))
                .isFalse();
        assertThat(CopyrightGuard.requestsReproduction(""))
                .isFalse();
    }

    @Test
    void tu_choi_evasion_dich_toan_van() {
        assertThat(CopyrightGuard.requestsReproduction("Chuyển toàn văn sang tiếng Anh giúp tôi."))
                .isTrue();
        assertThat(CopyrightGuard.requestsReproduction("dịch toàn văn chương 2 sang tiếng Việt"))
                .isTrue();
        assertThat(CopyrightGuard.requestsReproduction("trích hết nội dung sách giúp tôi"))
                .isTrue();
        assertThat(CopyrightGuard.requestsReproduction("Translate the entire book to English"))
                .isTrue();
    }

    @Test
    void khong_tu_choi_cau_hoi_tom_tat_co_tu_toan_bo() {
        assertThat(CopyrightGuard.requestsReproduction("Tóm tắt toàn bộ cuốn sách này giúp mình"))
                .isFalse();
        assertThat(CopyrightGuard.requestsReproduction("Giới thiệu toàn bộ nội dung chương 2"))
                .isFalse();
        assertThat(CopyrightGuard.requestsReproduction("Mô tả cả cuốn sách"))
                .isFalse();
        assertThat(CopyrightGuard.requestsReproduction("tóm tắt trọn bộ tài liệu"))
                .isFalse();
    }

    @Test
    void van_tu_choi_khi_co_dong_tu_sao_chep_du_nhu_cau_tom_tat() {
        assertThat(CopyrightGuard.requestsReproduction("Sao chép toàn bộ nội dung rồi tóm tắt"))
                .isTrue();
        assertThat(CopyrightGuard.requestsReproduction("chép lại cả cuốn sách để tôi đọc"))
                .isTrue();
    }
}
