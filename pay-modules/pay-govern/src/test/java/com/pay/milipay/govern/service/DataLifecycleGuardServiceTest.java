package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import com.pay.milipay.govern.service.impl.DataLifecycleGuardServiceImpl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.govern.service.DataLifecycleGuardService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** F-12 / P1-13：归档、销毁、清理三入口必须按保全作用域拒绝。 */
class DataLifecycleGuardServiceTest {

    private DataLifecycleGuardService service(boolean held, boolean riskAvailable) {
        @SuppressWarnings("unchecked")
        ObjectProvider<RiskApi> provider = mock(ObjectProvider.class);
        RiskApi risk = mock(RiskApi.class);
        when(risk.underLegalHold(any(RiskApi.HoldScope.class))).thenReturn(held);
        when(provider.getIfAvailable()).thenReturn(riskAvailable ? risk : null);
        com.pay.milipay.govern.repository.LifecycleScopeTenantRepository tenantMapper =
                mock(com.pay.milipay.govern.repository.LifecycleScopeTenantRepository.class);
        when(tenantMapper.findMerchantNos(any())).thenReturn(java.util.List.of("M1"));
        com.pay.milipay.govern.repository.LifecycleScopeRepository scopeMapper =
                mock(com.pay.milipay.govern.repository.LifecycleScopeRepository.class);
        when(scopeMapper.findAccountNos(any())).thenReturn(java.util.List.of("ACC1"));
        return new DataLifecycleGuardServiceImpl(provider, tenantMapper, scopeMapper);
    }

    @Test
    void archive_destroy_cleanup_rejected_under_hold() {
        DataLifecycleGuardService held = service(true, true);

        assertThatThrownBy(() -> held.assertArchiveAllowed("T1", "M1"))
                .isInstanceOf(BizException.class).hasMessageContaining("司法保全");
        assertThatThrownBy(() -> held.assertDestroyAllowed("T1", "M1"))
                .isInstanceOf(BizException.class).hasMessageContaining("司法保全");
        assertThatThrownBy(() -> held.assertCleanupAllowed("T1", "M1"))
                .isInstanceOf(BizException.class).hasMessageContaining("司法保全");
    }

    @Test
    void archive_allowed_when_no_hold() {
        service(false, true).assertArchiveAllowed("T1", "M1");
    }

    @Test
    void merchant_hold_blocks_tenant_level_archive() {
        DataLifecycleGuardService scoped = scopedService(true, false);

        assertThatThrownBy(() -> scoped.assertArchiveAllowed("T1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("司法保全");
    }

    @Test
    void account_hold_blocks_tenant_level_destroy() {
        DataLifecycleGuardService scoped = scopedService(false, true);

        assertThatThrownBy(() -> scoped.assertDestroyAllowed("T1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("司法保全");
    }

    @SuppressWarnings("unchecked")
    private DataLifecycleGuardService scopedService(boolean mchHeld, boolean accountHeld) {
        ObjectProvider<RiskApi> provider = mock(ObjectProvider.class);
        RiskApi risk = mock(RiskApi.class);
        when(risk.underLegalHold(any(RiskApi.HoldScope.class))).thenAnswer(inv -> {
            RiskApi.HoldScope scope = inv.getArgument(0);
            return (mchHeld && "M1".equals(scope.mchNo()))
                    || (accountHeld && "ACC1".equals(scope.accountNo()));
        });
        when(provider.getIfAvailable()).thenReturn(risk);
        com.pay.milipay.govern.repository.LifecycleScopeTenantRepository tenantMapper =
                mock(com.pay.milipay.govern.repository.LifecycleScopeTenantRepository.class);
        when(tenantMapper.findMerchantNos("T1")).thenReturn(java.util.List.of("M1"));
        com.pay.milipay.govern.repository.LifecycleScopeRepository scopeMapper =
                mock(com.pay.milipay.govern.repository.LifecycleScopeRepository.class);
        when(scopeMapper.findAccountNos("T1")).thenReturn(java.util.List.of("ACC1"));
        return new DataLifecycleGuardServiceImpl(provider, tenantMapper, scopeMapper);
    }

    @Test
    void risk_service_missing_fails_closed() {
        assertThatThrownBy(() -> service(false, false).assertDestroyAllowed("T1", "M1"))
                .isInstanceOf(BizException.class).hasMessageContaining("风控服务不可用");
    }
}
