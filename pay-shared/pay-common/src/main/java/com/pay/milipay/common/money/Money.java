package com.pay.milipay.common.money;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 金额值对象：一律以 long 分表达，币种固定 CNY。
 *
 * <p>禁止 double/float/BigDecimal 参与金额。字符串解析只接受 {@code 123}、{@code 123.4}、
 * {@code 123.45} 三种形态，且小数位不超过 2。</p>
 */
public record Money(long fen, String currency) implements Comparable<Money> {

    public static final String CNY = "CNY";
    private static final Pattern YUAN_PATTERN = Pattern.compile("-?\\d{1,15}(\\.\\d{1,2})?");

    public Money {
        if (!CNY.equals(currency)) {
            throw new IllegalArgumentException("only CNY is supported");
        }
    }

    public static Money ofFen(long fen) {
        return new Money(fen, CNY);
    }

    public static Money zero() {
        return new Money(0L, CNY);
    }

    /**
     * 把元字符串解析为分。只做十进制移位，不做浮点运算。
     */
    public static Money parseYuan(String yuan) {
        Objects.requireNonNull(yuan, "yuan");
        String text = yuan.trim();
        if (!YUAN_PATTERN.matcher(text).matches()) {
            throw new IllegalArgumentException("invalid amount: " + yuan);
        }
        boolean negative = text.startsWith("-");
        String unsigned = negative ? text.substring(1) : text;
        int dot = unsigned.indexOf('.');
        String integerPart = dot < 0 ? unsigned : unsigned.substring(0, dot);
        String fractionPart = dot < 0 ? "" : unsigned.substring(dot + 1);
        long yuanValue = Long.parseLong(integerPart);
        long fenValue = Math.multiplyExact(yuanValue, 100L);
        if (fractionPart.length() == 1) {
            fenValue = Math.addExact(fenValue, Long.parseLong(fractionPart) * 10L);
        } else if (fractionPart.length() == 2) {
            fenValue = Math.addExact(fenValue, Long.parseLong(fractionPart));
        }
        return ofFen(negative ? -fenValue : fenValue);
    }

    public Money add(Money other) {
        assertSameCurrency(other);
        return new Money(Math.addExact(fen, other.fen), currency);
    }

    public Money subtract(Money other) {
        assertSameCurrency(other);
        return new Money(Math.subtractExact(fen, other.fen), currency);
    }

    public boolean isNegative() {
        return fen < 0;
    }

    public boolean isZero() {
        return fen == 0;
    }

    /** 元展示串，例如 {@code 99.62}；仅用于展示，不参与计算。 */
    public String formatYuan() {
        long absolute = Math.abs(fen);
        String sign = fen < 0 ? "-" : "";
        long yuanPart = absolute / 100;
        long fraction = absolute % 100;
        return sign + yuanPart + "." + (fraction < 10 ? "0" + fraction : String.valueOf(fraction));
    }

    private void assertSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("currency mismatch");
        }
    }

    @Override
    public int compareTo(Money other) {
        assertSameCurrency(other);
        return Long.compare(fen, other.fen);
    }
}
