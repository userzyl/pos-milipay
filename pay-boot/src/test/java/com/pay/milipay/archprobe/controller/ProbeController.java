package com.pay.milipay.archprobe.controller;

import com.pay.milipay.boot.arch.fixture.repository.model.FakePo;
import org.springframework.transaction.annotation.Transactional;

/**
 * ArchUnit 探针 fixture（F10 #2/#5/#12）：
 * controller 故意依赖 repository 模型并在方法上使用 @Transactional。
 */
public class ProbeController {

    private final FakePo po = new FakePo();

    @Transactional
    public void save() {
    }

    public FakePo detail() {
        return po;
    }
}
