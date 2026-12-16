package com.pay.milipay.boot.arch.fixture.export;

/**
 * ArchUnit 探针 fixture（S12 / §11.6 字段门禁）合规对照：Export 类但不含
 * status_display/statusDisplay 引用，规则不得误伤。
 */
public class CleanExportProbe {

    public String status;

    public String readStatus() {
        return status;
    }
}
