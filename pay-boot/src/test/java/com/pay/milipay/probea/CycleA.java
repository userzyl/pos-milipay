package com.pay.milipay.probea;

/** ArchUnit 探针 fixture：与 probeb.CycleB 形成跨切片循环依赖。 */
public class CycleA {
    private com.pay.milipay.probeb.CycleB other;
}
