package com.pay.milipay.govern.service;

import com.pay.milipay.govern.repository.model.SaasBillAdjustPO;
import com.pay.milipay.govern.repository.model.SaasBillPO;
import com.pay.milipay.govern.repository.model.SaasSubscriptionPO;
import com.pay.milipay.govern.repository.model.SaasUsagePO;
import java.time.LocalDateTime;

public interface SaasService {

    public SaasBillAdjustPO createDisputeAdjust(String tenantId, String billNo, long amount, String reason, String operator);
    public SaasSubscriptionPO subscribe(String tenantId, String planNo, LocalDateTime startAt, LocalDateTime endAt);
    public SaasUsagePO recordUsage(String tenantId, String period, String metric, long qty, long billableQty, String ruleVersion);
    public SaasBillPO generateBill(String tenantId, String period, String planNo, long discount, String adjustNo, LocalDateTime dueAt);
    public SaasBillPO voidBill(String tenantId, String billNo, String reason);
    public SaasBillPO markPaid(String tenantId, String billNo);
}
