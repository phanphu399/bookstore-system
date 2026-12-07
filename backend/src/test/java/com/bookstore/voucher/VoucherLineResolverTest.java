package com.bookstore.voucher;

import com.bookstore.voucher.dto.VoucherValidateRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit test dựng VoucherLine từ item preview ở checkout. */
@ExtendWith(MockitoExtension.class)
class VoucherLineResolverTest {

    @Mock
    private NamedParameterJdbcTemplate jdbc;

    @Test
    @DisplayName("danh sách rỗng trả về empty mà không query DB")
    void emptyItemsSkipsDatabase() {
        VoucherLineResolver resolver = new VoucherLineResolver(jdbc);
        assertThat(resolver.resolve(List.of())).isEmpty();
        assertThat(resolver.resolveParams(List.of("invalid-uuid:1", "abc"))).isEmpty();
        verifyNoInteractions(jdbc);
    }

    @Test
    @DisplayName("gộp số lượng trùng bookId và dựng đúng VoucherLine từ dữ liệu DB")
    @SuppressWarnings("unchecked")
    void mergesDuplicateBookIdsAndLoadsLines() {
        VoucherLineResolver resolver = new VoucherLineResolver(jdbc);
        UUID bookId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID authorId = UUID.randomUUID();

        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of(invokeRow(bookId, new BigDecimal("120000"), categoryId, authorId)));

        List<VoucherLine> lines = resolver.resolve(List.of(
                new VoucherValidateRequest.Item(bookId, 1),
                new VoucherValidateRequest.Item(bookId, 2)
        ));

        assertThat(lines).hasSize(1);
        VoucherLine line = lines.get(0);
        assertThat(line.bookId()).isEqualTo(bookId);
        assertThat(line.categoryId()).isEqualTo(categoryId);
        assertThat(line.authorId()).isEqualTo(authorId);
        assertThat(line.quantity()).isEqualTo(3);
        assertThat(line.subtotal()).isEqualByComparingTo("360000");
    }

    @SuppressWarnings("unchecked")
    private static Object invokeRow(UUID bookId, BigDecimal price, UUID categoryId, UUID authorId) {
        try {
            Class<?> rowClass = Class.forName("com.bookstore.voucher.VoucherLineResolver$BookRow");
            var ctor = rowClass.getDeclaredConstructors()[0];
            ctor.setAccessible(true);
            return ctor.newInstance(bookId, price, categoryId, authorId);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
