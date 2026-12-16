package com.pay.milipay.kernel.money;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 元/分换算的唯一实现（§4.11.3、§4.11.6 硬约束）。
 *
 * <p>平台内部金额一律 <code>long</code> 分，禁止 <code>double</code>/<code>float</code>；
 * 渠道协议要求"元"字符串时只允许经本类转换，且转换点只能出现在适配器层。
 * 用 {@link BigDecimal#valueOf(long)} 而非 <code>fen / 100.0</code>，
 * 避免二进制浮点在 1 分精度上产生 0.009999… 一类误差。</p>
 */
public final class MoneyUnitConverter {

    private static final int YUAN_SCALE = 2;

    private MoneyUnitConverter() {
    }

    /**
     * 分 → 元字符串（固定两位小数，HALF_UP）。
     *
     * <p>负数（退款、分账回退）同样保留符号，不外抛，避免调用方各自补分支。</p>
     *
     * @param fen 金额（分），任意 long
     * @return 两位小数的元金额，如 {@code 1234 -> "12.34"}
     */
    public static String fenToYuan(long fen) {
        return BigDecimal.valueOf(fen).movePointLeft(2).setScale(YUAN_SCALE, RoundingMode.HALF_UP)
                .toPlainString();
    }

    /**
     * 分 → 元 {@link BigDecimal}，需要参与后续运算时使用。
     *
     * @param fen 金额（分）
     * @return 两位小数的元金额，永不为 null
     */
    public static BigDecimal fenToYuanDecimal(long fen) {
        return BigDecimal.valueOf(fen).movePointLeft(2).setScale(YUAN_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 元字符串 → 分（精确换算，禁止静默截断）。
     *
     * <p>渠道回调里的"元"金额必须精确落到分；多出第三位小数直接拒绝，
     * 否则 0.001 元的舍入方向会随实现变化，对账恒等式失效。</p>
     *
     * @param yuan 元金额字符串，可为负数
     * @return 金额（分）
     * @throws IllegalArgumentException 为空、非法数字或精度超过两位小数
     */
    public static long yuanToFenExact(String yuan) {
        if (yuan == null || yuan.isBlank()) {
            throw new IllegalArgumentException("金额为空");
        }
        BigDecimal value;
        try {
            value = new BigDecimal(yuan.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("金额非法: " + yuan, e);
        }
        if (value.stripTrailingZeros().scale() > YUAN_SCALE) {
            throw new IllegalArgumentException("金额精度超过两位小数: " + yuan);
        }
        return value.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact();
    }

    /**
     * 是否需要拒绝的金额。用于回调前置校验，不参与运算。
     *
     * @param yuan 元金额字符串
     * @return true 表示无法精确换算到分
     */
    public static boolean isUnparsable(String yuan) {
        try {
            yuanToFenExact(yuan);
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** 元/分比率，供需要展示"元"的报表使用；不落库。 */
    public static long yuanToFen(long yuan) {
        return Math.multiplyExact(yuan, 100L);
    }
}
