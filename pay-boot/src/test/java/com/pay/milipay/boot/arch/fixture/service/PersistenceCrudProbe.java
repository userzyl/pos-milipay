package com.pay.milipay.boot.arch.fixture.service;

/**
 * ArchUnit 探针 fixture（F10 #18 合法形态）：持久化 CRUD 命名中的 split 是分账单名词，
 * 不是尾差分配算法，规则不得误伤。
 */
public class PersistenceCrudProbe {

    public Object selectSplitOrders() {
        return null;
    }

    public int deleteSplitOrders() {
        return 0;
    }
}
