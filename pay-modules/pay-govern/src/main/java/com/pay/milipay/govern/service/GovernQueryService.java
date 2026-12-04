package com.pay.milipay.govern.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.govern.entity.ApprovalOrderPO;
import com.pay.milipay.govern.entity.ConfigItemPO;
import com.pay.milipay.govern.entity.SaasEntitlementPO;
import com.pay.milipay.govern.entity.SaasPlanPO;
import com.pay.milipay.govern.mapper.ApprovalOrderMapper;
import com.pay.milipay.govern.mapper.ConfigItemMapper;
import com.pay.milipay.govern.mapper.SaasEntitlementMapper;
import com.pay.milipay.govern.mapper.SaasPlanMapper;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 治理域只读查询（P2-12 管理接口）。 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class GovernQueryService {
    private final ApprovalOrderMapper approvalMapper;
    private final ConfigItemMapper configMapper;
    private final SaasPlanMapper planMapper;
    private final SaasEntitlementMapper entitlementMapper;

    public GovernQueryService(ApprovalOrderMapper approvalMapper, ConfigItemMapper configMapper,
                              SaasPlanMapper planMapper, SaasEntitlementMapper entitlementMapper) {
        this.approvalMapper = approvalMapper;
        this.configMapper = configMapper;
        this.planMapper = planMapper;
        this.entitlementMapper = entitlementMapper;
    }

    public List<ApprovalOrderPO> approvals(String status) {
        QueryWrapper<ApprovalOrderPO> q = new QueryWrapper<ApprovalOrderPO>().orderByDesc("id");
        if (status != null && !status.isBlank()) q.eq("status", status);
        return approvalMapper.selectList(q);
    }

    public List<ConfigItemPO> configs(String scopeType) {
        QueryWrapper<ConfigItemPO> q = new QueryWrapper<ConfigItemPO>().orderByDesc("id");
        if (scopeType != null && !scopeType.isBlank()) q.eq("scope_type", scopeType);
        return configMapper.selectList(q);
    }

    public List<SaasPlanPO> plans() {
        return planMapper.selectList(new QueryWrapper<SaasPlanPO>().orderByDesc("id"));
    }

    public List<SaasEntitlementPO> entitlements(String tenantId) {
        QueryWrapper<SaasEntitlementPO> q = new QueryWrapper<SaasEntitlementPO>().orderByDesc("id");
        if (tenantId != null && !tenantId.isBlank()) q.eq("tenant_id", tenantId);
        return entitlementMapper.selectList(q);
    }
}
