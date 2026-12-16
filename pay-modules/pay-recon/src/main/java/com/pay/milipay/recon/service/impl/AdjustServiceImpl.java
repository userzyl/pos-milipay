package com.pay.milipay.recon.service.impl;

import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.recon.repository.model.AdjustOrderPO;
import com.pay.milipay.recon.repository.AdjustOrderRepository;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 调账/冲正（P2-11）：挂原单、原因码必填、双人复核；执行需已复核，记账凭证由结算域回填。
 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class AdjustServiceImpl implements AdjustService {

    private final AdjustOrderRepository mapper;

    public AdjustServiceImpl(AdjustOrderRepository mapper) {
        this.mapper = mapper;
    }

    public AdjustOrderPO create(String tenantId, String bizType, String refNo, String direction,
                                long amount, String reasonCode, String operator) {
        if (tenantId == null || refNo == null || reasonCode == null || amount <= 0
                || (!"IN".equals(direction) && !"OUT".equals(direction))) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        AdjustOrderPO po = new AdjustOrderPO();
        po.adjustNo = "AD" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.bizType = bizType == null ? "ADJUST" : bizType;
        po.refNo = refNo;
        po.direction = direction;
        po.amount = amount;
        po.reasonCode = reasonCode;
        po.status = "PENDING";
        mapper.insert(po);
        return po;
    }

    public AdjustOrderPO review(String adjustNo, String reviewer1, String reviewer2, String operator) {
        AdjustOrderPO po = require(adjustNo);
        if (!"PENDING".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        if (reviewer1 == null || reviewer2 == null || reviewer1.equalsIgnoreCase(reviewer2)
                || reviewer1.equals(operator) || reviewer2.equals(operator)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "调账必须双人复核且不得同人");
        }
        po.reviewer1 = reviewer1;
        po.reviewer2 = reviewer2;
        po.status = "REVIEWED";
        mapper.updateById(po);
        return po;
    }

    public AdjustOrderPO execute(String adjustNo, String voucherNo) {
        AdjustOrderPO po = require(adjustNo);
        if (!"REVIEWED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "调账未复核");
        }
        po.status = "EXECUTED";
        po.voucherNo = voucherNo;
        po.executedAt = java.time.LocalDateTime.now();
        mapper.updateById(po);
        return po;
    }

    private AdjustOrderPO require(String adjustNo) {
        AdjustOrderPO po = mapper.selectOne(new Query<AdjustOrderPO>()
                .eq("adjust_no", adjustNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }
}
