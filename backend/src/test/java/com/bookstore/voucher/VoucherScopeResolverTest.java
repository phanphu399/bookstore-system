package com.bookstore.voucher;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test phạm vi áp dụng: khi voucher giới hạn theo danh mục / sách / tác giả thì chỉ phần
 * tiền hàng thuộc phạm vi mới được tính vào điều kiện và mức giảm.
 */
class VoucherScopeResolverTest {

    private final UUID categoryId = UUID.randomUUID();
    private final UUID otherCategoryId = UUID.randomUUID();
    private final UUID bookId = UUID.randomUUID();
    private final UUID authorId = UUID.randomUUID();

    private VoucherLine line(UUID book, UUID category, UUID author, String price, int qty) {
        return new VoucherLine(book, category, author, new BigDecimal(price), qty);
    }

    @Test
    @DisplayName("không có phạm vi → toàn bộ tiền hàng là eligible")
    void noScopeUsesWholeOrder() {
        List<VoucherLine> lines = List.of(
                line(bookId, categoryId, authorId, "100000", 2),
                line(UUID.randomUUID(), otherCategoryId, UUID.randomUUID(), "50000", 1));

        BigDecimal eligible = VoucherScopeResolver.eligibleSubtotal(lines, List.of());

        assertThat(eligible).isEqualByComparingTo("250000");
    }

    @Test
    @DisplayName("phạm vi theo danh mục → chỉ tính dòng thuộc danh mục đó")
    void categoryScope() {
        List<VoucherLine> lines = List.of(
                line(bookId, categoryId, authorId, "100000", 2),
                line(UUID.randomUUID(), otherCategoryId, UUID.randomUUID(), "50000", 1));
        List<VoucherScope> scopes = List.of(VoucherScope.ofCategory(UUID.randomUUID(), categoryId));

        BigDecimal eligible = VoucherScopeResolver.eligibleSubtotal(lines, scopes);

        assertThat(eligible).isEqualByComparingTo("200000");
    }

    @Test
    @DisplayName("phạm vi theo sách → chỉ tính đúng cuốn sách đó")
    void bookScope() {
        List<VoucherLine> lines = List.of(
                line(bookId, categoryId, authorId, "100000", 1),
                line(UUID.randomUUID(), categoryId, authorId, "70000", 1));
        List<VoucherScope> scopes = List.of(VoucherScope.ofBook(UUID.randomUUID(), bookId));

        BigDecimal eligible = VoucherScopeResolver.eligibleSubtotal(lines, scopes);

        assertThat(eligible).isEqualByComparingTo("100000");
    }

    @Test
    @DisplayName("phạm vi theo tác giả → tính mọi sách của tác giả đó")
    void authorScope() {
        List<VoucherLine> lines = List.of(
                line(bookId, categoryId, authorId, "100000", 1),
                line(UUID.randomUUID(), otherCategoryId, authorId, "40000", 2),
                line(UUID.randomUUID(), otherCategoryId, UUID.randomUUID(), "90000", 1));
        List<VoucherScope> scopes = List.of(VoucherScope.ofAuthor(UUID.randomUUID(), authorId));

        BigDecimal eligible = VoucherScopeResolver.eligibleSubtotal(lines, scopes);

        assertThat(eligible).isEqualByComparingTo("180000");
    }

    @Test
    @DisplayName("nhiều loại phạm vi cùng lúc → dòng khớp bất kỳ loại nào đều được tính")
    void multipleScopeKinds() {
        List<VoucherLine> lines = List.of(
                line(UUID.randomUUID(), categoryId, UUID.randomUUID(), "100000", 1),
                line(UUID.randomUUID(), otherCategoryId, UUID.randomUUID(), "50000", 1),
                line(bookId, otherCategoryId, authorId, "30000", 1));
        List<VoucherScope> scopes = List.of(
                VoucherScope.ofCategory(UUID.randomUUID(), categoryId),
                VoucherScope.ofAuthor(UUID.randomUUID(), authorId));

        BigDecimal eligible = VoucherScopeResolver.eligibleSubtotal(lines, scopes);

        // Dòng 1 khớp category, dòng 2 không khớp gì, dòng 3 khớp cả book lẫn author.
        assertThat(eligible).isEqualByComparingTo("130000");
    }

    @Test
    @DisplayName("không dòng nào khớp phạm vi → eligible bằng 0")
    void noMatchingLines() {
        List<VoucherLine> lines = List.of(
                line(UUID.randomUUID(), otherCategoryId, UUID.randomUUID(), "100000", 1));
        List<VoucherScope> scopes = List.of(VoucherScope.ofCategory(UUID.randomUUID(), categoryId));

        BigDecimal eligible = VoucherScopeResolver.eligibleSubtotal(lines, scopes);

        assertThat(eligible).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("giỏ rỗng → eligible bằng 0")
    void emptyLines() {
        BigDecimal eligible = VoucherScopeResolver.eligibleSubtotal(
                List.of(), List.of(VoucherScope.ofCategory(UUID.randomUUID(), categoryId)));

        assertThat(eligible).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("dòng có giá null hoặc số lượng 0 không làm hỏng tổng")
    void degenerateLines() {
        List<VoucherLine> lines = List.of(
                line(bookId, categoryId, authorId, "100000", 1),
                new VoucherLine(UUID.randomUUID(), categoryId, authorId, null, 1),
                line(UUID.randomUUID(), categoryId, authorId, "50000", 0));

        BigDecimal eligible = VoucherScopeResolver.eligibleSubtotal(lines, List.of());

        assertThat(eligible).isEqualByComparingTo("100000");
    }

    @Test
    @DisplayName("toàn bộ đơn nằm trong phạm vi → isFullyCovered = true")
    void fullyCovered() {
        List<VoucherLine> lines = List.of(line(bookId, categoryId, authorId, "100000", 1));
        List<VoucherScope> scopes = List.of(VoucherScope.ofCategory(UUID.randomUUID(), categoryId));

        assertThat(VoucherScopeResolver.isFullyCovered(lines, scopes)).isTrue();
    }

    @Test
    @DisplayName("chỉ một phần đơn nằm trong phạm vi → isFullyCovered = false")
    void partiallyCovered() {
        List<VoucherLine> lines = List.of(
                line(bookId, categoryId, authorId, "100000", 1),
                line(UUID.randomUUID(), otherCategoryId, UUID.randomUUID(), "50000", 1));
        List<VoucherScope> scopes = List.of(VoucherScope.ofCategory(UUID.randomUUID(), categoryId));

        assertThat(VoucherScopeResolver.isFullyCovered(lines, scopes)).isFalse();
    }

    @Test
    @DisplayName("tách dòng eligible / không eligible để hiển thị chi tiết checkout")
    void splitsLines() {
        VoucherLine inScope = line(bookId, categoryId, authorId, "100000", 1);
        VoucherLine outScope = line(UUID.randomUUID(), otherCategoryId, UUID.randomUUID(), "50000", 1);
        List<VoucherScope> scopes = List.of(VoucherScope.ofCategory(UUID.randomUUID(), categoryId));

        var split = VoucherScopeResolver.splitEligible(List.of(inScope, outScope), scopes);

        assertThat(split.get(true)).containsExactly(inScope);
        assertThat(split.get(false)).containsExactly(outScope);
    }

    @Test
    @DisplayName("dòng hàng null an toàn — không ném lỗi")
    void nullLineIgnored() {
        List<VoucherLine> lines = new java.util.ArrayList<>();
        lines.add(null);
        lines.add(line(bookId, categoryId, authorId, "100000", 1));

        BigDecimal eligible = VoucherScopeResolver.eligibleSubtotal(lines, List.of());

        assertThat(eligible).isEqualByComparingTo("100000");
    }

    @Test
    @DisplayName("VoucherScope.type() suy ra đúng từ cột khác null")
    void scopeTypeInference() {
        UUID id = UUID.randomUUID();

        assertThat(VoucherScope.ofCategory(id, categoryId).type()).isEqualTo(VoucherScopeType.CATEGORY);
        assertThat(VoucherScope.ofBook(id, bookId).type()).isEqualTo(VoucherScopeType.BOOK);
        assertThat(VoucherScope.ofAuthor(id, authorId).type()).isEqualTo(VoucherScopeType.AUTHOR);
    }
}