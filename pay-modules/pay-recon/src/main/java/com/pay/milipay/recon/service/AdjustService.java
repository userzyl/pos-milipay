package com.pay.milipay.recon.service;

import com.pay.milipay.recon.repository.model.AdjustOrderPO;

public interface AdjustService {

    public AdjustOrderPO create(String tenantId, String bizType, String refNo, String direction, long amount, String reasonCode, String operator);
    public AdjustOrderPO review(String adjustNo, String reviewer1, String reviewer2, String operator);
    public AdjustOrderPO execute(String adjustNo, String voucherNo);
}
