package com.pay.milipay.recon.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.recon.AdjustOrderApi;
import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.repository.model.AdjustOrderPO;
import com.pay.milipay.recon.repository.AdjustOrderRepository;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 调账单契约实现（FIN-10）：供结算域手工过账前校验双人复核、过账后回写执行结果。
 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class AdjustOrderApiImpl implements AdjustOrderApi {

    private final AdjustOrderRepository mapper;

    public AdjustOrderApiImpl(AdjustOrderRepository mapper) {
        this.mapper = mapper;
    }

    @Override
    public AdjustSnapshot requireReviewed(String adjustNo) {
        if (adjustNo == null || adjustNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "调账单号缺失");
        }
        AdjustOrderPO po = require(adjustNo);
        if (!"REVIEWED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "调账未完成双人复核: " + po.status);
        }
        if (po.reviewer1 == null || po.reviewer1.isBlank()
                || po.reviewer2 == null || po.reviewer2.isBlank()
                || po.reviewer1.equalsIgnoreCase(po.reviewer2)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "调账复核人不完整或同人");
        }
        return snapshot(po);
    }

    @Override
    public AdjustSnapshot markExecuted(String adjustNo, String voucherNo) {
        AdjustOrderPO po = require(adjustNo);
        if (!"REVIEWED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "调账未复核，禁止执行: " + po.status);
        }
        po.status = "EXECUTED";
        po.voucherNo = voucherNo;
        po.executedAt = LocalDateTime.now();
        mapper.updateById(po);
        return snapshot(po);
    }

    private AdjustOrderPO require(String adjustNo) {
        AdjustOrderPO po = mapper.selectOne(new Query<AdjustOrderPO>()
                .eq("adjust_no", adjustNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "调账单不存在: " + adjustNo);
        }
        return po;
    }

    private static AdjustSnapshot snapshot(AdjustOrderPO po) {
        return new AdjustSnapshot(po.adjustNo, po.tenantId, po.status,
                po.amount == null ? 0L : po.amount, po.reasonCode,
                po.reviewer1, po.reviewer2, po.voucherNo);
    }
}
