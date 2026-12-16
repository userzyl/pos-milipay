package com.pay.milipay.boot.arch.fixture.export;

/**
 * ArchUnit 探针 fixture（S12 / §11.6 字段门禁）：故意在 Export 类中声明并读取
 * statusDisplay，验证"对账/导出代码不得引用 status_display"规则真实报红。
 */
public class StatusDisplayExportProbe {

    public String statusDisplay;

    public String readStatusDisplay() {
        return statusDisplay;
    }
}
