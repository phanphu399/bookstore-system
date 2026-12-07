package com.bookstore.voucher;

import com.bookstore.voucher.dto.VoucherValidateRequest;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Dựng danh sách {@link VoucherLine} từ cặp {@code (bookId, quantity)} cho màn hình xem
 * trước mã giảm giá ở checkout.
 *
 * <p>Dùng {@link NamedParameterJdbcTemplate} giống {@link VoucherScopeNameResolver} để
 * module {@code voucher} không phải phụ thuộc trực tiếp vào repository của {@code book}.
 */
@Component
public class VoucherLineResolver {

    private final NamedParameterJdbcTemplate jdbc;

    public VoucherLineResolver(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Chuyển các item từ body {@code /vouchers/validate} thành {@link VoucherLine}. */
    public List<VoucherLine> resolve(List<VoucherValidateRequest.Item> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        for (VoucherValidateRequest.Item item : items) {
            if (item == null || item.bookId() == null || item.quantity() <= 0) {
                continue;
            }
            quantities.merge(item.bookId(), item.quantity(), Integer::sum);
        }
        return loadLines(quantities);
    }

    /**
     * Chuyển query param dạng {@code item=<bookId>:<quantity>} của {@code /vouchers/mine}
     * và {@code /vouchers/best} thành {@link VoucherLine}. Mục sai định dạng được bỏ qua.
     */
    public List<VoucherLine> resolveParams(List<String> rawItems) {
        if (rawItems == null || rawItems.isEmpty()) {
            return List.of();
        }
        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        for (String raw : rawItems) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            int sep = raw.indexOf(':');
            if (sep <= 0 || sep >= raw.length() - 1) {
                continue;
            }
            try {
                UUID bookId = UUID.fromString(raw.substring(0, sep).trim());
                int qty = Integer.parseInt(raw.substring(sep + 1).trim());
                if (qty > 0) {
                    quantities.merge(bookId, qty, Integer::sum);
                }
            } catch (IllegalArgumentException ignored) {
                // Bỏ qua tham số sai định dạng để giữ tính tương thích cho endpoint GET.
            }
        }
        return loadLines(quantities);
    }

    private List<VoucherLine> loadLines(Map<UUID, Integer> quantities) {
        if (quantities.isEmpty()) {
            return List.of();
        }
        String sql = """
                SELECT id, price, category_id, author_id
                FROM books
                WHERE id IN (:ids) AND deleted = false
                """;
        List<BookRow> rows = jdbc.query(
                sql,
                new MapSqlParameterSource("ids", new ArrayList<>(quantities.keySet())),
                (rs, rowNum) -> new BookRow(
                        rs.getObject("id", UUID.class),
                        rs.getBigDecimal("price"),
                        rs.getObject("category_id", UUID.class),
                        rs.getObject("author_id", UUID.class)));

        List<VoucherLine> lines = new ArrayList<>(rows.size());
        for (BookRow row : rows) {
            int qty = quantities.getOrDefault(row.id(), 0);
            if (qty > 0 && row.price() != null) {
                lines.add(new VoucherLine(row.id(), row.categoryId(), row.authorId(), row.price(), qty));
            }
        }
        return lines;
    }

    private record BookRow(UUID id, BigDecimal price, UUID categoryId, UUID authorId) {
    }
}
