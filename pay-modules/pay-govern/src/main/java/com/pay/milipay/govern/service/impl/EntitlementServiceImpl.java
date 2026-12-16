package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.model.SaasEntitlementPO;
import com.pay.milipay.govern.repository.SaasEntitlementRepository;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 能力位（P2-12）：enabled=0 必须返回 CAPABILITY_NOT_ENABLED，不得静默消失；
 * 配额型能力位超限同样拒绝。停机影响等级单独记录，不与能力位开通混用。
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class EntitlementServiceImpl implements EntitlementService {

    private final SaasEntitlementRepository mapper;

    public EntitlementServiceImpl(SaasEntitlementRepository mapper) {
        this.mapper = mapper;
    }

    public SaasEntitlementPO require(String tenantId, String capabilityCode) {
        SaasEntitlementPO po = mapper.selectOne(new Query<SaasEntitlementPO>()
                .eq("tenant_id", tenantId).eq("capability_code", capabilityCode)
                .eq("scope_type", "TENANT").eq("scope_id", tenantId).last("LIMIT 1"));
        LocalDateTime now = LocalDateTime.now();
        if (po == null || po.enabled == null || po.enabled == 0
                || po.effectiveFrom == null || po.effectiveFrom.isAfter(now)
                || (po.effectiveTo != null && !po.effectiveTo.isAfter(now))) {
            throw new BizException(CommonErrorCode.CAPABILITY_NOT_ENABLED,
                    "能力未开通: " + capabilityCode);
        }
        return po;
    }

    /** 配额型能力位消费一次；超限拒绝，不静默降级。 */
    public SaasEntitlementPO consume(String tenantId, String capabilityCode, long amount) {
        SaasEntitlementPO po = require(tenantId, capabilityCode);
        if (po.quotaLimit != null) {
            long used = po.quotaUsed == null ? 0 : po.quotaUsed;
            if (used + amount > po.quotaLimit) {
                throw new BizException(CommonErrorCode.CAPABILITY_NOT_ENABLED,
                        "能力配额已用尽: " + capabilityCode);
            }
            po.quotaUsed = used + amount;
            mapper.updateById(po);
        }
        return po;
    }
}
