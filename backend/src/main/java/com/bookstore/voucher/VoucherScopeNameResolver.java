package com.bookstore.voucher;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Dịch id phạm vi (danh mục / sách / tác giả) sang tên để admin không phải nhìn uuid.
 *
 * <p>Dùng {@link NamedParameterJdbcTemplate} thay vì inject repository của module
 * {@code book}/{@code author}: voucher chỉ cần tên hiển thị chứ không cần entity, nên
 * không nên tạo phụ thuộc sang hai module khác chỉ để đọc một cột tên.
 */
@Component
public class VoucherScopeNameResolver {

    private final NamedParameterJdbcTemplate jdbc;

    public VoucherScopeNameResolver(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** key = {@code String.valueOf(targetId)}, value = tên hiển thị. */
    public Map<String, String> resolveNames(List<VoucherScope> scopes) {
        Map<String, String> result = new HashMap<>();
        if (scopes == null || scopes.isEmpty()) {
            return result;
        }
        collectInto(result, scopes, VoucherScope::getCategoryId, "CATEGORY");
        collectInto(result, scopes, VoucherScope::getBookId, "BOOK");
        collectInto(result, scopes, VoucherScope::getAuthorId, "AUTHOR");
        return result;
    }

    /**
     * Gộp id theo từng loại rồi query một lần, tránh N+1 khi mã có nhiều phạm vi.
     *
     * <p>Phải dùng {@code = any(:ids)} chứ không phải {@code in (:ids)}: mảng UUID trong
     * native query cần toán tử any, còn {@code in} sẽ không khớp kiểu.
     */
    private void collectInto(Map<String, String> target,
                            List<VoucherScope> scopes,
                            Function<VoucherScope, UUID> idOf,
                            String kind) {
        UUID[] ids = scopes.stream()
                .map(idOf)
                .filter(Objects::nonNull)
                .distinct()
                .toArray(UUID[]::new);
        if (ids.length == 0) {
            return;
        }
        String sql = "select id, " + nameColumnOf(kind) + " as name from " + tableOf(kind)
                + " where id = any(:ids)";
        MapSqlParameterSource params = new MapSqlParameterSource("ids", ids);
        jdbc.query(sql, params, rs -> {
            target.put(String.valueOf(rs.getObject("id", UUID.class)), rs.getString("name"));
        });
    }

    private String tableOf(String kind) {
        return switch (kind) {
            case "CATEGORY" -> "categories";
            case "BOOK" -> "books";
            default -> "authors";
        };
    }

    private String nameColumnOf(String kind) {
        // Sách dùng cột `title`, danh mục và tác giả dùng `name`.
        return "BOOK".equals(kind) ? "title" : "name";
    }

    /** Tên phân khúc theo id — dùng cho chi tiết mã. */
    public Map<UUID, String> segmentNames(CustomerSegmentRepository repository, List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return repository.findAllById(ids).stream()
                .collect(Collectors.toMap(CustomerSegment::getId, CustomerSegment::getName));
    }
}