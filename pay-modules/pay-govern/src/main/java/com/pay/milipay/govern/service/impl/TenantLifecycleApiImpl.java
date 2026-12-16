package com.pay.milipay.govern.service.impl;

import com.pay.milipay.contracts.govern.TenantLifecycleApi;
import com.pay.milipay.govern.service.TenantLifecycleService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 租户生命周期契约实现（P1-18）：把 pay-merchant 停用作业链的"租户级停用"
 * 接到六态机 {@link TenantLifecycleServiceImpl#transition}，状态合法性
 * 全部由 {@code TenantLifecycleStateMachine} 裁决，这里只做委托。
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TenantLifecycleApiImpl implements TenantLifecycleApi {

    private final TenantLifecycleService lifecycleService;

    public TenantLifecycleApiImpl(TenantLifecycleService lifecycleService) {
        this.lifecycleService = lifecycleService;
    }

    @Override
    public void transitionTo(String tenantId, String target, String remark) {
        lifecycleService.transition(tenantId, target, remark);
    }
}
