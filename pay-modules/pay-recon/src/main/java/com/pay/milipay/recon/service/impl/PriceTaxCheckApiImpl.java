package com.pay.milipay.recon.service.impl;

import com.pay.milipay.contracts.recon.PriceTaxCheckApi;
import com.pay.milipay.recon.service.PriceTaxService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 价税巡检记录契约实现（FIN-04）。
 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class PriceTaxCheckApiImpl implements PriceTaxCheckApi {

    private final PriceTaxService priceTaxService;

    public PriceTaxCheckApiImpl(PriceTaxService priceTaxService) {
        this.priceTaxService = priceTaxService;
    }

    @Override
    public void record(String tenantId, String period, String bizType, String billNo,
                       long expectedTax, long actualTax) {
        priceTaxService.check(tenantId, period, bizType, billNo, expectedTax, actualTax);
    }
}
