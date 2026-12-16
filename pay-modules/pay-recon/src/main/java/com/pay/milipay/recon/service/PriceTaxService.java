package com.pay.milipay.recon.service;

import com.pay.milipay.recon.repository.model.PriceTaxCheckPO;

public interface PriceTaxService {

    public PriceTaxCheckPO check(String tenantId, String period, String bizType, String billNo, long expectedTax, long actualTax);
    public void assertNoOpenFailure(String tenantId, String period);
    public long countOpenFailure(String tenantId, String period);
}
