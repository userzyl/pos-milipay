package com.pay.milipay.kernel.money;

/**
 * 金额舍入。只接受非负分子与正分母，避免负数舍入的方向歧义。
 */
public enum Rounding {

    HALF_UP {
        @Override
        public long apply(long numerator, long denominator) {
            long quotient = numerator / denominator;
            long remainder = numerator % denominator;
            return remainder * 2 >= denominator ? quotient + 1 : quotient;
        }
    },

    DOWN {
        @Override
        public long apply(long numerator, long denominator) {
            return numerator / denominator;
        }
    },

    HALF_EVEN {
        @Override
        public long apply(long numerator, long denominator) {
            long quotient = numerator / denominator;
            long remainder = numerator % denominator;
            long doubled = remainder * 2;
            if (doubled > denominator) {
                return quotient + 1;
            }
            if (doubled == denominator && (quotient & 1L) == 1L) {
                return quotient + 1;
            }
            return quotient;
        }
    };

    public abstract long apply(long numerator, long denominator);
}
