package com.pay.milipay.kernel.archprobe;

import java.math.BigDecimal;

/** ArchUnit 探针 fixture（F10 #13）：kernel 金额字段故意使用 double/float/BigDecimal。 */
public class KernelMoneyProbe {
    public double doubleAmount;
    public float floatAmount;
    public BigDecimal decimalAmount;
}
