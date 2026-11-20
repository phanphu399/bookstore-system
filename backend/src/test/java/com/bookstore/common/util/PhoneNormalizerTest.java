package com.bookstore.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chuẩn hoá SĐT dùng chung cho tra cứu đơn + đếm lượt dùng voucher khách vãng lai (V60).
 */
class PhoneNormalizerTest {

    @Test
    @DisplayName("bỏ mọi ký tự không phải chữ số")
    void stripsNonDigits() {
        assertThat(PhoneNormalizer.normalize("0912 345 678")).isEqualTo("0912345678");
        assertThat(PhoneNormalizer.normalize("0912-345-678")).isEqualTo("0912345678");
        assertThat(PhoneNormalizer.normalize("(0912) 345.678")).isEqualTo("0912345678");
    }

    @Test
    @DisplayName("đầu +84 đổi về 0")
    void convertsCountryCode() {
        assertThat(PhoneNormalizer.normalize("+84 912 345 678")).isEqualTo("0912345678");
        assertThat(PhoneNormalizer.normalize("84912345678")).isEqualTo("0912345678");
    }

    @Test
    @DisplayName("null / rỗng / không có chữ số → null")
    void invalidInputs() {
        assertThat(PhoneNormalizer.normalize(null)).isNull();
        assertThat(PhoneNormalizer.normalize("")).isNull();
        assertThat(PhoneNormalizer.normalize("abc-xyz")).isNull();
    }

    @Test
    @DisplayName("số 10 chữ số giữ nguyên")
    void keepsTenDigitNumber() {
        assertThat(PhoneNormalizer.normalize("0912345678")).isEqualTo("0912345678");
    }
}