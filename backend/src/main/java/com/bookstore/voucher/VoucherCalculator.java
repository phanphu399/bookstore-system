package com.bookstore.voucher;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

/**
 * Tính số tiền giảm cho từng loại mã — lõi toán của hệ thống voucher.
 *
 * <p>Tách riêng khỏi {@link VoucherService} vì đây là phần thuần toán, không cần DB:
 * nhờ vậy test được bằng {@code new VoucherCalculator()} mà không mock gì, và cùng một
 * bộ quy tắc dùng được cho cả checkout lẫn màn hình "mua trước xem thử".
 */
public final class VoucherCalculator {

    /** Mọi khoản tiền trả về đều làm tròn xuống đồng — không bán cho khách 0,4đ. */
    private static final int SCALE = 0;
    private static final RoundingMode ROUNDING = RoundingMode.FLOOR;

    private VoucherCalculator() {
    }

    /**
     * Số tiền giảm cho một mã.
     *
     * @param voucher      mã
     * @param eligibleBase tiền hàng được tính (đã áp phạm vi — xem
     *                     {@link VoucherScopeResolver}) với mã PERCENT/TIERED/BUY_X_GET_Y;
     *                     với mã FIXED thì chính là tổng đơn
     * @param orderTotal   tổng tiền hàng của cả đơn — chặn giảm vượt giá trị đơn
     * @param shippingFee  phí vận chuyển trước khi áp mã (0 nếu miễn phí)
     * @param lines        dòng hàng, bắt buộc với {@link VoucherType#BUY_X_GET_Y}
     * @return số tiền giảm (không âm, không vượt giá trị áp dụng được)
     */
    public static BigDecimal compute(Voucher voucher,
                                     BigDecimal eligibleBase,
                                     BigDecimal orderTotal,
                                     BigDecimal shippingFee,
                                     List<VoucherLine> lines) {
        BigDecimal base = orZero(eligibleBase);
        BigDecimal total = orZero(orderTotal);
        BigDecimal ship = orZero(shippingFee);

        BigDecimal raw = switch (voucher.getType()) {
            case PERCENT -> percentOf(base, voucher.getValue());
            case FIXED -> voucher.getValue();
            case TIERED -> tieredAmount(voucher, base);
            case FREE_SHIPPING -> ship;
            case BUY_X_GET_Y -> buyXGetY(voucher, lines);
        };

        if (raw == null || raw.signum() <= 0) {
            return BigDecimal.ZERO;
        }

        // max_discount: trần cho từng lần dùng. Mã miễn ship cũng bị trần này áp,
        // vì nếu admin đặt max_discount = 50k thì ý định là "mỗi đơn giảm tối đa 50k".
        if (voucher.getMaxDiscount() != null && raw.compareTo(voucher.getMaxDiscount()) > 0) {
            raw = voucher.getMaxDiscount();
        }

        // Không được giảm nhiều hơn giá trị thực mà nó tác động lên: mã miễn ship không
        // giảm được quá phí ship, mã theo phạm vi không giảm quá tiền hàng trong phạm vi,
        // và không mã nào giảm quá tổng giá trị đơn.
        BigDecimal ceiling = voucher.getType().affectsShipping() ? ship : total.min(base);
        if (raw.compareTo(ceiling) > 0) {
            raw = ceiling;
        }

        if (raw.signum() < 0) {
            return BigDecimal.ZERO;
        }
        return raw.setScale(SCALE, ROUNDING);
    }

    private static BigDecimal percentOf(BigDecimal base, BigDecimal percent) {
        if (base.signum() <= 0 || percent == null) {
            return BigDecimal.ZERO;
        }
        return base.multiply(percent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    /** Bậc cao nhất đơn đạt tới; chưa đạt bậc nào thì không giảm. */
    private static BigDecimal tieredAmount(Voucher voucher, BigDecimal base) {
        VoucherTier tier = VoucherTiersConverter.highestReached(voucher.getTiers(), base);
        return tier == null ? BigDecimal.ZERO : tier.discount();
    }

    /**
     * Mua X tặng Y: cứ mỗi nhóm đủ {@code buyXQuantity} bản thì giảm {@code value}% giá
     * bản rẻ nhất trong nhóm đó.
     *
     * <p>Cách này giống "mua 2 giảm 50% bản thứ 3" của sàn TMĐT: khách cứ mua đủ số lượng
     * thì tự động có thêm lợi ích, không cần admin tính tay.
     */
    private static BigDecimal buyXGetY(Voucher voucher, List<VoucherLine> lines) {
        Integer buyX = voucher.getBuyXQuantity();
        if (buyX == null || buyX < 2 || lines == null || lines.isEmpty() || voucher.getValue() == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal percent = voucher.getValue();

        // Cần giá TỪNG bản, nên nhân ra rồi sort toàn cục: sắp xếp theo giá giảm dần thì
        // "bản rẻ nhất của mỗi nhóm" chính là phần tử ở vị trí (n-1) * buyX trong mỗi nhóm buyX.
        List<BigDecimal> unitPrices = lines.stream()
                .flatMap(line -> java.util.stream.IntStream.range(0, Math.max(line.quantity(), 0))
                        .mapToObj(i -> line.unitPrice()))
                .filter(price -> price != null)
                .sorted(Comparator.reverseOrder())
                .toList();

        BigDecimal total = BigDecimal.ZERO;
        for (int groupEnd = buyX - 1; groupEnd < unitPrices.size(); groupEnd += buyX) {
            BigDecimal cheapest = unitPrices.get(groupEnd);
            total = total.add(percentOf(cheapest, percent));
        }
        return total;
    }

    /**
     * Sắp xếp danh sách mã theo mức giảm tốt nhất cho khách.
     *
     * <p>Ưu tiên số tiền giảm thực tế, sau đó mới tới {@code priority} và hạn dùng sớm hơn:
     * nếu chỉ so "value" thì mã 10% trên đơn 1 triệu thắng mã 100k trên đơn 100k, dù
     * khách thực tế tiết kiệm nhiều hơn với mã kia.
     *
     * @param vouchers        các mã ứng viên
     * @param discountOf      tính số tiền giảm thực tế của mã với đơn hiện tại
     */
    public static List<Voucher> sortByBestDeal(
            List<Voucher> vouchers,
            java.util.function.Function<Voucher, BigDecimal> discountOf) {
        return vouchers.stream()
                .sorted(Comparator
                        .comparing((Voucher v) -> orZero(discountOf.apply(v))).reversed()
                        .thenComparing(Comparator.comparingInt(Voucher::getPriority).reversed())
                        .thenComparing(Voucher::getExpiresAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}