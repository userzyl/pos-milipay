package com.pay.milipay.recon.service.impl;

import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.recon.repository.model.PriceTaxCheckPO;
import com.pay.milipay.recon.repository.PriceTaxCheckRepository;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 价税巡检（P2-11）：应计与实计不一致即 FAIL，FAIL 单据阻断结算（由结算调用方检查）。
 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class PriceTaxServiceImpl implements PriceTaxService {

    private final PriceTaxCheckRepository mapper;

    public PriceTaxServiceImpl(PriceTaxCheckRepository mapper) {
        this.mapper = mapper;
    }

    public PriceTaxCheckPO check(String tenantId, String period, String bizType, String billNo,
                                 long expectedTax, long actualTax) {
        if (tenantId == null || period == null || bizType == null || billNo == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        PriceTaxCheckPO po = new PriceTaxCheckPO();
        po.checkNo = "PT" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.period = period;
        po.bizType = bizType;
        po.billNo = billNo;
        po.expectedTax = expectedTax;
        po.actualTax = actualTax;
        po.delta = actualTax - expectedTax;
        po.result = po.delta == 0 ? "PASS" : "FAIL";
        po.handled = 0;
        mapper.insert(po);
        return po;
    }

    /** 结算前校验：存在未处置 FAIL 即拒绝。 */
    public void assertNoOpenFailure(String tenantId, String period) {
        if (countOpenFailure(tenantId, period) > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "存在未处置价税异常");
        }
    }

    /** 未处置价税异常计数；结算三前置之一（07-6 §3.2）。 */
    public long countOpenFailure(String tenantId, String period) {
        Long count = mapper.selectCount(new Query<PriceTaxCheckPO>()
                .eq("tenant_id", tenantId).eq("period", period)
                .eq("result", "FAIL").eq("handled", 0));
        return count == null ? 0 : count;
    }
}
