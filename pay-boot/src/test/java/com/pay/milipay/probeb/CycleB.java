package com.pay.milipay.probeb;

/** ArchUnit 探针 fixture：与 probea.CycleA 形成跨切片循环依赖。 */
public class CycleB {
    private com.pay.milipay.probea.CycleA other;
}
