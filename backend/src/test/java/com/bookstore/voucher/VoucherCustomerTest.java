package com.bookstore.voucher;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Danh tính khách khi kiểm tra/áp mã: tài khoản vs khách vãng lai (V60).
 */
class VoucherCustomerTest {

    @Test
    @DisplayName("user: có userId, không phải khách vãng lai")
    void userFactory() {
        UUID id = UUID.randomUUID();
        VoucherCustomer customer = VoucherCustomer.user(id);
        assertThat(customer.userId()).isEqualTo(id);
        assertThat(customer.guestPhone()).isNull();
        assertThat(customer.isGuest()).isFalse();
    }

    @Test
    @DisplayName("guest: userId null, SĐT được chuẩn hoá")
    void guestFactoryNormalizesPhone() {
        VoucherCustomer customer = VoucherCustomer.guest("+84 912 345 678");
        assertThat(customer.userId()).isNull();
        assertThat(customer.guestPhone()).isEqualTo("0912345678");
        assertThat(customer.isGuest()).isTrue();
    }

    @Test
    @DisplayName("guest với SĐT rỗng → guestPhone null")
    void guestWithBlankPhone() {
        VoucherCustomer customer = VoucherCustomer.guest("  ");
        assertThat(customer.isGuest()).isTrue();
        assertThat(customer.guestPhone()).isNull();
    }
}