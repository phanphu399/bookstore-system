package com.bookstore.voucher;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.List;

/**
 * Chuyển {@code vouchers.tiers} (JSONB) <-> {@code List<VoucherTier>}.
 *
 * <p>Tự viết thay vì dùng {@code @JdbcTypeCode(SqlTypes.JSON)} + Jackson để cột JSONB
 * không kéo thêm phụ thuộc vào đường dẫn Hibernate 7 và để xử lý NULL rõ ràng.
 *
 * <p>Quy ước: {@code null} và {@code []} đều quy về {@link List#of()} — mã TIERED thiếu
 * bậc thì không khớp bậc nào và bị chặn bằng thông báo rõ ràng, thay vì NPE lúc checkout.
 */
@Converter
public class VoucherTiersConverter implements AttributeConverter<List<VoucherTier>, String> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<VoucherTier>> TYPE = new TypeReference<>() {
    };

    @Override
    public String convertToDatabaseColumn(List<VoucherTier> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(tiers);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Không serialize được bậc thang của voucher: " + e.getMessage(), e);
        }
    }

    @Override
    public List<VoucherTier> convertToEntityAttribute(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<VoucherTier> parsed = MAPPER.readValue(json, TYPE);
            return parsed == null ? List.of() : parsed;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Dữ liệu bậc thang của voucher không hợp lệ: " + e.getMessage(), e);
        }
    }

    /** Bậc cao nhất mà đơn đạt tới, hoặc {@code null} nếu chưa đạt bậc nào. */
    public static VoucherTier highestReached(List<VoucherTier> tiers, java.math.BigDecimal orderAmount) {
        if (tiers == null || tiers.isEmpty() || orderAmount == null) {
            return null;
        }
        VoucherTier best = null;
        for (VoucherTier tier : tiers) {
            if (tier == null || tier.minOrder() == null) {
                continue;
            }
            if (orderAmount.compareTo(tier.minOrder()) >= 0
                    && (best == null || tier.minOrder().compareTo(best.minOrder()) > 0)) {
                best = tier;
            }
        }
        return best;
    }

    /** Bậc kế tiếp sau {@code minOrder} — dùng cho thông báo "mua thêm X để giảm thêm Y". */
    public static VoucherTier nextTier(List<VoucherTier> tiers, java.math.BigDecimal orderAmount) {
        if (tiers == null || tiers.isEmpty() || orderAmount == null) {
            return null;
        }
        VoucherTier best = null;
        for (VoucherTier tier : tiers) {
            if (tier == null || tier.minOrder() == null) {
                continue;
            }
            if (orderAmount.compareTo(tier.minOrder()) < 0
                    && (best == null || tier.minOrder().compareTo(best.minOrder()) < 0)) {
                best = tier;
            }
        }
        return best;
    }
}