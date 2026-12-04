package com.pay.milipay.settle.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.entity.PayoutOrderPO;
import com.pay.milipay.settle.entity.SettleOrderPO;
import com.pay.milipay.settle.mapper.PayoutOrderMapper;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 划付单（P2-10）：草稿 → 双人复核 → 提交 → 回执。永不自动划付，复核人不得与创建人相同。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class PayoutService {

    private final PayoutOrderMapper payoutMapper;
    private final SettleService settleService;

    public PayoutService(PayoutOrderMapper payoutMapper, SettleService settleService) {
        this.payoutMapper = payoutMapper;
        this.settleService = settleService;
    }

    public PayoutOrderPO create(String tenantId, String settleNo, long amount, String payeeAccountNo,
                                String createdBy) {
        SettleOrderPO settle = settleService.require(tenantId, settleNo);
        if (!"CONFIRMED".equals(settle.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "结算单未确认");
        }
        if (amount <= 0 || amount > settle.net) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "划付金额超过应结金额");
        }
        PayoutOrderPO po = new PayoutOrderPO();
        po.payoutNo = "PO" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.settleNo = settleNo;
        po.tenantId = tenantId;
        po.amount = amount;
        po.payeeAccountNo = payeeAccountNo;
        po.status = "DRAFT";
        payoutMapper.insert(po);
        return po;
    }

    /** 双人复核：两人必须不同，且均不得为划付创建人。 */
    public PayoutOrderPO review(String tenantId, String payoutNo, String reviewer1, String reviewer2,
                                String createdBy) {
        PayoutOrderPO po = require(tenantId, payoutNo);
        if (!"DRAFT".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        if (reviewer1 == null || reviewer2 == null || reviewer1.isBlank() || reviewer2.isBlank()
                || reviewer1.equalsIgnoreCase(reviewer2)
                || reviewer1.equals(createdBy) || reviewer2.equals(createdBy)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "划付必须双人复核且不得同人");
        }
        po.reviewer1 = reviewer1;
        po.reviewer2 = reviewer2;
        po.status = "REVIEWED";
        payoutMapper.updateById(po);
        return po;
    }

    public PayoutOrderPO submit(String tenantId, String payoutNo) {
        PayoutOrderPO po = require(tenantId, payoutNo);
        if (!"REVIEWED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        po.status = "SUBMITTED";
        po.submittedAt = LocalDateTime.now();
        payoutMapper.updateById(po);
        return po;
    }

    /** 回执：只有 SUBMITTED 可落 PAID；未知不自动重试，由人工处理。 */
    public PayoutOrderPO markPaid(String tenantId, String payoutNo) {
        PayoutOrderPO po = require(tenantId, payoutNo);
        if (!"SUBMITTED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        po.status = "PAID";
        po.paidAt = LocalDateTime.now();
        payoutMapper.updateById(po);
        return po;
    }

    public PayoutOrderPO require(String tenantId, String payoutNo) {
        PayoutOrderPO po = payoutMapper.selectOne(new QueryWrapper<PayoutOrderPO>()
                .eq("tenant_id", tenantId).eq("payout_no", payoutNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }
}
