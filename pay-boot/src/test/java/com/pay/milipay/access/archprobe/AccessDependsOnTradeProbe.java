package com.pay.milipay.access.archprobe;

/** ArchUnit 探针 fixture（F10 #15）：access 层故意依赖业务模块实现。 */
public class AccessDependsOnTradeProbe {
    private com.pay.milipay.trade.archprobe.TradeProbe trade;
}
