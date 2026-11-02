package com.bookstore.voucher;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Xác định "eligible subtotal" — tiền hàng được phép áp mã khi voucher có phạm vi
 * (scope). Nếu mã không có scope nào thì áp toàn đơn.
 *
 * <p>Quy ước: PERCENT/TIERED/BUY_X_GET_Y dùng eligibleBase (có thể là tiền hàng thuộc
 * phạm vi), FIXED dùng toàn bộ tổng đơn (để giảm cố định một lần). FREE_SHIPPING không
 * dùng tiền hàng.
 */
public final class VoucherScopeResolver {

    private VoucherScopeResolver() {
    }

    /**
     * Tính eligible subtotal (tiền hàng) từ danh sách dòng.
     *
     * @param lines  các dòng hàng của đơn
     * @param scopes phạm vi của voucher; rỗng -> toàn bộ
     * @return tổng tiền các dòng nằm trong phạm vi
     */
    public static BigDecimal eligibleSubtotal(List<VoucherLine> lines, List<VoucherScope> scopes) {
        if (lines == null || lines.isEmpty()) {
            return BigDecimal.ZERO;
        }
        if (scopes == null || scopes.isEmpty()) {
            return totalSubtotal(lines);
        }

        // Nhanh gọn: đưa các target vào Set để tra cứu O(1) theo loại
        Set<UUID> categoryIds = toSet(scopes.stream()
                .filter(s -> s.getCategoryId() != null)
                .map(VoucherScope::getCategoryId)
                .toList());
        Set<UUID> bookIds = toSet(scopes.stream()
                .filter(s -> s.getBookId() != null)
                .map(VoucherScope::getBookId)
                .toList());
        Set<UUID> authorIds = toSet(scopes.stream()
                .filter(s -> s.getAuthorId() != null)
                .map(VoucherScope::getAuthorId)
                .toList());

        BigDecimal sum = BigDecimal.ZERO;
        for (VoucherLine line : lines) {
            if (line == null) {
                continue;
            }
            boolean match = false;
            if (!bookIds.isEmpty() && line.bookId() != null && bookIds.contains(line.bookId())) {
                match = true;
            }
            if (!match && !categoryIds.isEmpty() && line.categoryId() != null
                    && categoryIds.contains(line.categoryId())) {
                match = true;
            }
            if (!match && !authorIds.isEmpty() && line.authorId() != null
                    && authorIds.contains(line.authorId())) {
                match = true;
            }
            if (match) {
                sum = sum.add(line.subtotal());
            }
        }
        return sum;
    }

    /** Kiểm tra xem toàn bộ đơn có nằm trong phạm vi không (hữu ích cho thông báo admin). */
    public static boolean isFullyCovered(List<VoucherLine> lines, List<VoucherScope> scopes) {
        if (scopes == null || scopes.isEmpty()) {
            return true;
        }
        BigDecimal eligible = eligibleSubtotal(lines, scopes);
        return totalSubtotal(lines).compareTo(eligible) == 0;
    }

    /** Phân loại dòng theo phạm vi — dùng khi hiển thị breakdown tại checkout. */
    public static Map<Boolean, List<VoucherLine>> splitEligible(List<VoucherLine> lines, List<VoucherScope> scopes) {
        if (lines == null || lines.isEmpty()) {
            return Map.of(true, List.of(), false, List.of());
        }
        if (scopes == null || scopes.isEmpty()) {
            return Map.of(true, withoutNulls(lines), false, List.of());
        }

        Set<UUID> categoryIds = toSet(scopes.stream()
                .filter(s -> s.getCategoryId() != null).map(VoucherScope::getCategoryId).toList());
        Set<UUID> bookIds = toSet(scopes.stream()
                .filter(s -> s.getBookId() != null).map(VoucherScope::getBookId).toList());
        Set<UUID> authorIds = toSet(scopes.stream()
                .filter(s -> s.getAuthorId() != null).map(VoucherScope::getAuthorId).toList());

        List<VoucherLine> eligibleList = lines.stream()
                .filter(line -> matches(line, bookIds, categoryIds, authorIds))
                .toList();
        List<VoucherLine> ineligibleList = lines.stream()
                .filter(line -> !matches(line, bookIds, categoryIds, authorIds))
                .toList();
        return Map.of(true, eligibleList, false, ineligibleList);
    }

    private static boolean matches(VoucherLine line,
                                  Set<UUID> bookIds,
                                  Set<UUID> categoryIds,
                                  Set<UUID> authorIds) {
        if (line == null) {
            return false;
        }
        if (bookIds != null && !bookIds.isEmpty() && line.bookId() != null && bookIds.contains(line.bookId())) {
            return true;
        }
        if (categoryIds != null && !categoryIds.isEmpty() && line.categoryId() != null
                && categoryIds.contains(line.categoryId())) {
            return true;
        }
        if (authorIds != null && !authorIds.isEmpty() && line.authorId() != null
                && authorIds.contains(line.authorId())) {
            return true;
        }
        return false;
    }

    private static Set<UUID> toSet(List<UUID> list) {
        return list == null ? Set.of() : list.stream().collect(Collectors.toUnmodifiableSet());
    }

    private static List<VoucherLine> withoutNulls(List<VoucherLine> lines) {
        return lines.stream().filter(java.util.Objects::nonNull).toList();
    }

    private static BigDecimal totalSubtotal(List<VoucherLine> lines) {
        return withoutNulls(lines).stream()
                .map(VoucherLine::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}