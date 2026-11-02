package com.bookstore.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Truy vấn cấu hình phí vận chuyển (V50) — singleton id=1. */
public interface ShippingSettingsRepository extends JpaRepository<ShippingSettings, Integer> {

    /** Lấy cấu hình (luôn tồn tại dòng id=1 sau khi chạy migration V50). */
    default ShippingSettings getSingleton() {
        return findById(ShippingSettings.SINGLETON_ID)
                .orElseGet(ShippingSettings::freeShipping);
    }
}