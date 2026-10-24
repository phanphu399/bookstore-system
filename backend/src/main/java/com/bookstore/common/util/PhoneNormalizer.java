package com.bookstore.common.util;

/**
 * Chuẩn hoá số điện thoại để so khớp (tra cứu đơn, đếm lượt dùng voucher của
 * khách vãng lai).
 *
 * <p>Khách có thể gõ "0912 345 678", "+84912345678", "0912-345-678" cho cùng một
 * số. Bỏ hết ký tự không phải chữ số rồi đổi đầu +84 về 0 để mọi nơi so sánh dùng
 * chung một dạng "0912345678".
 */
public final class PhoneNormalizer {

    private PhoneNormalizer() {
    }

    /** Trả về chuỗi chỉ gồm chữ số (vd: "+84 912 345 678" → "0912345678"), hoặc null. */
    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return null;
        }
        // +84912345678 → 84912345678 (11 số) → 0912345678
        if (digits.length() > 10 && digits.startsWith("84")) {
            digits = "0" + digits.substring(2);
        }
        return digits;
    }
}
