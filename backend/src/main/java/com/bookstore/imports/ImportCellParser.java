package com.bookstore.imports;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Year;
import java.util.List;
import java.util.Locale;

/**
 * Chuyển chuỗi trong file sang kiểu dữ liệu thật, kèm thông báo lỗi tiếng Việt.
 *
 * <p>Điểm mấu chốt: ô trống trong file khác hẳn ô chứa giá trị sai. Ô trống được
 * hiểu là "admin không nhập" nên trả về {@code null} và để phần validate của
 * {@code *UpsertRequest} quyết định có được phép trống hay không. Còn ô có chữ
 * nhưng không đọc được thành số/năm thì đây là lỗi của file và phải báo đúng dòng.
 *
 * <p>Số trong file hay có dấu phẩy phân tách nghìn ("75,000") và khoảng trắng thừa
 * quanh giá trị, nên đều được dọn trước khi đọc.
 */
@Component
public class ImportCellParser {

    private final Validator validator;

    public ImportCellParser(Validator validator) {
        this.validator = validator;
    }

    /** Bỏ khoảng trắng thừa, đổi NBSP (hay dính khi copy từ Excel) về space thường. */
    public static String trim(String raw) {
        if (raw == null) {
            return null;
        }
        return raw.replace('\u00A0', ' ').replace('\uFEFF', ' ').trim();
    }

    /** Ô trống hoặc chỉ toàn khoảng trắng. */
    public static boolean isBlank(String raw) {
        String value = trim(raw);
        return value == null || value.isEmpty();
    }

    /** Chuỗi đã dọn, ô trống thì null. */
    public String text(String raw) {
        String value = trim(raw);
        return value == null || value.isEmpty() ? null : value;
    }

    /**
     * Số tiền. Với dữ liệu nhập tay trong một file, dấu phân cách không nhất quán là
     * bình thường: "75.000" của người Việt là bảy mươi lăm nghìn, còn "75000.5" của
     * người Anh là bảy mươi lăm nghìn lẻ năm. Cùng một dấu chấm, hai ý nghĩa, nên phải
     * suy ra theo quy tắc bên dưới chứ không xoá thẳng dấu chấm.
     */
    public BigDecimal decimal(String raw, String field, String label, ImportContext ctx) {
        String value = trim(raw);
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(normalizeNumericSeparators(value));
        } catch (NumberFormatException ex) {
            ctx.error(field, label + " không phải số hợp lệ: \"" + value + "\"");
            return null;
        }
    }

    /**
     * Chuẩn hoá dấu phân cách thập phân theo thói quen Việt Nam, chấp nhận cả kiểu
     * quốc tế:
     *
     * <ol>
     *   <li>Có cả "." và ",": dấu xuất hiện sau cùng là dấu thập phân, dấu còn lại là
     *       dấu nghìn — "1.234,5" và "1,234.5" đều ra 1234.5.</li>
     *   <li>Chỉ có một loại dấu, lặp nhiều lần ("1.234.567"): là dấu nghìn, bỏ hết.</li>
     *   <li>Chỉ có một dấu, đúng 3 chữ số đứng sau ("75.000", "75,000"): coi là dấu
     *       nghìn. Đây là ca phổ biến nhất với giá tiền VND là số nguyên.</li>
     *   <li>Còn lại ("75000.5", "0,5"): là dấu thập phân.</li>
     * </ol>
     */
    private static String normalizeNumericSeparators(String value) {
        String digits = value.replace(" ", "");
        int lastDot = digits.lastIndexOf('.');
        int lastComma = digits.lastIndexOf(',');
        if (lastDot >= 0 && lastComma >= 0) {
            // Dấu xuất hiện sau cùng là dấu thập phân.
            int decimalAt = Math.max(lastDot, lastComma);
            return (digits.substring(0, decimalAt).replace(".", "").replace(",", ""))
                    + "." + digits.substring(decimalAt + 1);
        }
        char separator = lastDot >= 0 ? '.' : (lastComma >= 0 ? ',' : 0);
        if (separator == 0) {
            return digits;
        }
        int first = digits.indexOf(separator);
        boolean repeated = digits.indexOf(separator, first + 1) >= 0;
        int decimals = digits.length() - digits.lastIndexOf(separator) - 1;
        if (repeated || decimals == 3) {
            return digits.replace(String.valueOf(separator), "");
        }
        return digits.replace(',', '.');
    }

    /** Số nguyên không âm (tồn kho, số lượng). */
    public Integer nonNegativeInt(String raw, String field, String label, ImportContext ctx) {
        String value = trim(raw);
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            int parsed = Integer.parseInt(value.replace(" ", ""));
            if (parsed < 0) {
                ctx.error(field, label + " không được âm: " + parsed);
                return null;
            }
            return parsed;
        } catch (NumberFormatException ex) {
            ctx.error(field, label + " phải là số nguyên: \"" + value + "\"");
            return null;
        }
    }

    /** Năm trong khoảng hợp lý cho ấn phẩm; trả null khi ô trống. */
    public Integer year(String raw, String field, String label, ImportContext ctx) {
        String value = trim(raw);
        if (value == null || value.isEmpty()) {
            return null;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            ctx.error(field, label + " phải là năm (số nguyên): \"" + value + "\"");
            return null;
        }
        if (parsed < MIN_BOOK_YEAR || parsed > Year.now().getValue() + 1) {
            ctx.error(field, label + " nằm ngoài khoảng hợp lệ "
                    + MIN_BOOK_YEAR + "-" + (Year.now().getValue() + 1) + ": " + parsed);
            return null;
        }
        return parsed;
    }

    /** Năm sinh/năm thành lập: biên rộng hơn vì tác giả có thể mất rất sớm. */
    public Integer historicalYear(String raw, String field, String label, ImportContext ctx) {
        String value = trim(raw);
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 1000 || parsed > Year.now().getValue()) {
                ctx.error(field, label + " nằm ngoài khoảng hợp lệ 1000-" + Year.now().getValue()
                        + ": " + parsed);
                return null;
            }
            return parsed;
        } catch (NumberFormatException ex) {
            ctx.error(field, label + " phải là năm (số nguyên): \"" + value + "\"");
            return null;
        }
    }

    /** Giá làm tròn 2 chữ số thập phân để khớp {@code numeric(12,2)}. */
    public BigDecimal money(String raw, String field, String label, ImportContext ctx) {
        BigDecimal value = decimal(raw, field, label, ctx);
        if (value == null) {
            return null;
        }
        if (value.signum() < 0) {
            ctx.error(field, label + " không được âm: " + value.toPlainString());
            return null;
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Ô nhiều giá trị: "Văn học, Lịch sử" hoặc "Văn học|Lịch sử". Ô trống thì null.
     * Bỏ khoảng trắng thừa và loại trùng, giữ nguyên thứ tự xuất hiện.
     */
    public List<String> list(String raw) {
        String value = trim(raw);
        if (value == null || value.isEmpty()) {
            return null;
        }
        return java.util.Arrays.stream(value.split("[,;|]"))
                .map(String::trim)
                .filter(part -> !part.isEmpty())
                .distinct()
                .toList();
    }

    /**
     * Đối chiếu ràng buộc của {@code *UpsertRequest} để dùng lại đúng thông báo
     * của form nhập tay, thay vì viết lại một bộ quy tắc thứ hai dễ lệch nhau.
     */
    public <T> void validateBean(T request, ImportContext ctx) {
        for (ConstraintViolation<T> violation : validator.validate(request)) {
            ctx.error(lastNode(violation.getPropertyPath().toString()),
                    violation.getMessage());
        }
    }

    /**
     * Thuộc tính {@code @AssertTrue} sinh ra một property tên class như
     * {@code yearRangeValid}; bỏ hậu tố "Valid" để báo đúng vào trường người dùng quan tâm.
     */
    private static String lastNode(String propertyPath) {
        String last = propertyPath.contains(".")
                ? propertyPath.substring(propertyPath.lastIndexOf('.') + 1)
                : propertyPath;
        return last.endsWith("Valid") ? last.substring(0, last.length() - "Valid".length()) : last;
    }

    /** Bỏ khoảng trắng/dấu gạch trong ISBN trước khi kiểm tra. */
    public static String normalizeIsbn(String raw) {
        String value = trim(raw);
        if (value == null || value.isEmpty()) {
            return null;
        }
        return value.replace("-", "").replace(" ", "");
    }

    /** Cột trùng khớp khi so khớp tiêu đề: bỏ dấu, hạ chữ, gộp khoảng trắng. */
    public static String normalizeHeader(String raw) {
        String value = trim(raw);
        if (value == null) {
            return "";
        }
        return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^a-zA-Z0-9]+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    /** Ấn phẩm hiện đại không thể xuất bản trước năm in dậy. */
    private static final int MIN_BOOK_YEAR = 1400;
}