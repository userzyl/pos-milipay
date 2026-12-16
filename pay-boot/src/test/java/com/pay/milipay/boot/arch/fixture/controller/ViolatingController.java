package com.pay.milipay.boot.arch.fixture.controller;

import com.pay.milipay.boot.arch.fixture.repository.model.FakePo;

/** ArchUnit 探针 fixture：#5 故意返回 DO，规则必须报红。 */
public class ViolatingController {
    public FakePo detail() {
        return new FakePo();
    }
}
