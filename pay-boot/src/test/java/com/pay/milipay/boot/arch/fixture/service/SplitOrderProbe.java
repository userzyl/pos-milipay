package com.pay.milipay.boot.arch.fixture.service;

/**
 * ArchUnit 探针 fixture（F10 #18）：只含纯 split 关键字（无 tail），
 * 隔离在独立类中，确保 split 单关键字本身被命中。
 */
public class SplitOrderProbe {

    public void splitOrder() {
        // fixture only
    }
}
