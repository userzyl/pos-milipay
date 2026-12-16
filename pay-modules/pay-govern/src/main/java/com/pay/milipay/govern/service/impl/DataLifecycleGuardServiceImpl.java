package com.pay.milipay.govern.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.risk.RiskApi;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 数据生命周期三条链路的保全闸（01/19 §8.1、26 T-90 约束、F-12 / P1-13）。
 *
 * <p>归档、销毁、清理在真正执行前必须调用本服务；同租户 TENANT/MCH/ACCOUNT/ORDER
 * 任一 ACTIVE 保全都拒绝。风险服务缺失或查询失败一律 fail-closed（拒绝执行）。</p>
 *
 * <p>本类只做准入判定，不执行物理删除；实际归档/销毁作业在通过本闸后再执行。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class DataLifecycleGuardServiceImpl implements DataLifecycleGuardService {

    public static final String ARCHIVE = "ARCHIVE";
    public static final String DESTROY = "DESTROY";
    public static final String CLEANUP = "CLEANUP";

    private final ObjectProvider<RiskApi> riskApiProvider;
    private final com.pay.milipay.govern.repository.LifecycleScopeTenantRepository tenantScopeMapper;
    private final com.pay.milipay.govern.repository.LifecycleScopeRepository scopeMapper;

    public DataLifecycleGuardServiceImpl(ObjectProvider<RiskApi> riskApiProvider,
                                     com.pay.milipay.govern.repository.LifecycleScopeTenantRepository
                                             tenantScopeMapper,
                                     com.pay.milipay.govern.repository.LifecycleScopeRepository scopeMapper) {
        this.riskApiProvider = riskApiProvider;
        this.tenantScopeMapper = tenantScopeMapper;
        this.scopeMapper = scopeMapper;
    }

    /** 归档入口（按实际商户/账户作用域逐一匹配，不能只查 TENANT）。 */
    public void assertArchiveAllowed(String tenantId) {
        assertTenantScoped(ARCHIVE, tenantId);
    }

    /** 销毁入口（按实际商户/账户作用域逐一匹配）。 */
    public void assertDestroyAllowed(String tenantId) {
        assertTenantScoped(DESTROY, tenantId);
    }

    /** 自动清理入口（按实际商户/账户作用域逐一匹配）。 */
    public void assertCleanupAllowed(String tenantId) {
        assertTenantScoped(CLEANUP, tenantId);
    }

    /** 单商户入口（保留给已知商户的调用方）。 */
    public void assertArchiveAllowed(String tenantId, String mchNo) {
        assertNotHeld(ARCHIVE, new RiskApi.HoldScope(tenantId, mchNo, null, null));
    }

    public void assertDestroyAllowed(String tenantId, String mchNo) {
        assertNotHeld(DESTROY, new RiskApi.HoldScope(tenantId, mchNo, null, null));
    }

    public void assertCleanupAllowed(String tenantId, String mchNo) {
        assertNotHeld(CLEANUP, new RiskApi.HoldScope(tenantId, mchNo, null, null));
    }

    /**
     * 租户级动作：先查 TENANT，再按租户下全部商户号与账户号逐一查 MCH/ACCOUNT 保全。
     * 任一命中即阻断；作用域加载失败同样 fail-closed。
     */
    private void assertTenantScoped(String action, String tenantId) {
        assertNotHeld(action, new RiskApi.HoldScope(tenantId, null, null, null));
        try {
            for (String mchNo : tenantScopeMapper.findMerchantNos(tenantId)) {
                assertNotHeld(action, new RiskApi.HoldScope(tenantId, mchNo, null, null));
            }
            for (String accountNo : scopeMapper.findAccountNos(tenantId)) {
                assertNotHeld(action, new RiskApi.HoldScope(tenantId, null, accountNo, null));
            }
        } catch (BizException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "生命周期作用域加载失败，禁止" + action);
        }
    }

    private void assertNotHeld(String action, RiskApi.HoldScope scope) {
        RiskApi risk = riskApiProvider.getIfAvailable();
        if (risk == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "风控服务不可用，禁止" + action);
        }
        if (risk.underLegalHold(scope)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "司法保全中，禁止" + action);
        }
    }
}
