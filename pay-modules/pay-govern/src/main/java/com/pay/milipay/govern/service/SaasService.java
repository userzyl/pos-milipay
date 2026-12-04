package com.pay.milipay.govern.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.entity.SaasBillPO;
import com.pay.milipay.govern.entity.SaasSubscriptionPO;
import com.pay.milipay.govern.entity.SaasUsagePO;
import com.pay.milipay.govern.tenantmapper.SaasBillMapper;
import com.pay.milipay.govern.tenantmapper.SaasSubscriptionMapper;
import com.pay.milipay.govern.tenantmapper.SaasUsageMapper;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * SaaS 订阅/计量/账单（P2-12）：一个租户同时只有一个 ACTIVE 订阅；用量保留计费规则版本；
 * 账单按租户+账期唯一，争议不改原单（后续以调账/红冲处理）。
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class SaasService {

    private final SaasSubscriptionMapper subscriptionMapper;
    private final SaasUsageMapper usageMapper;
    private final SaasBillMapper billMapper;

    public SaasService(SaasSubscriptionMapper subscriptionMapper, SaasUsageMapper usageMapper,
                       SaasBillMapper billMapper) {
        this.subscriptionMapper = subscriptionMapper;
        this.usageMapper = usageMapper;
        this.billMapper = billMapper;
    }

    public SaasSubscriptionPO subscribe(String tenantId, String planNo, LocalDateTime startAt,
                                        LocalDateTime endAt) {
        Long active = subscriptionMapper.selectCount(new QueryWrapper<SaasSubscriptionPO>()
                .eq("tenant_id", tenantId).eq("status", "ACTIVE"));
        if (active != null && active > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "已有生效订阅");
        }
        SaasSubscriptionPO po = new SaasSubscriptionPO();
        po.subNo = "SB" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.planNo = planNo;
        po.startAt = startAt == null ? LocalDateTime.now() : startAt;
        po.endAt = endAt;
        po.status = "ACTIVE";
        subscriptionMapper.insert(po);
        return po;
    }

    public SaasUsagePO recordUsage(String tenantId, String period, String metric, long qty,
                                   long billableQty, String ruleVersion) {
        SaasUsagePO po = new SaasUsagePO();
        po.usageNo = "SU" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.period = period;
        po.metric = metric;
        po.qty = qty;
        po.billableQty = billableQty;
        po.ruleVersion = ruleVersion;
        usageMapper.insert(po);
        return po;
    }

    public SaasBillPO generateBill(String tenantId, String period, String planNo, long amount,
                                   long discount, LocalDateTime dueAt) {
        long payable = amount - discount;
        if (payable < 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID);
        }
        SaasBillPO existing = billMapper.selectOne(new QueryWrapper<SaasBillPO>()
                .eq("tenant_id", tenantId).eq("period", period).last("LIMIT 1"));
        if (existing != null) {
            return existing;
        }
        SaasBillPO po = new SaasBillPO();
        po.billNo = "BL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.period = period;
        po.planNo = planNo;
        po.amount = amount;
        po.discount = discount;
        po.payable = payable;
        po.status = "UNPAID";
        po.dueAt = dueAt;
        billMapper.insert(po);
        return po;
    }

    /** 争议处理：原账单只置 VOID，不改金额；后续以新账期或调账单重开，不覆盖原单。 */
    public SaasBillPO voidBill(String tenantId, String billNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "账单作废必须填写原因");
        }
        SaasBillPO po = billMapper.selectOne(new QueryWrapper<SaasBillPO>()
                .eq("tenant_id", tenantId).eq("bill_no", billNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if ("PAID".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "已支付账单不可作废");
        }
        po.status = "VOID";
        billMapper.updateById(po);
        return po;
    }

    public SaasBillPO markPaid(String tenantId, String billNo) {
        SaasBillPO po = billMapper.selectOne(new QueryWrapper<SaasBillPO>()
                .eq("tenant_id", tenantId).eq("bill_no", billNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"UNPAID".equals(po.status) && !"OVERDUE".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        po.status = "PAID";
        po.paidAt = LocalDateTime.now();
        billMapper.updateById(po);
        return po;
    }
}
