package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.service.impl.TenantLifecycleApiImpl;
import org.junit.jupiter.api.Test;

/** P1-18：租户生命周期契约实现只做委托，迁移合法性由六态机裁决。 */
class TenantLifecycleApiImplTest {

    @Test
    void delegatesTransitionToLifecycleService() {
        TenantLifecycleService lifecycle = mock(TenantLifecycleService.class);
        TenantLifecycleApiImpl api = new TenantLifecycleApiImpl(lifecycle);

        api.transitionTo("T1", "FROZEN", "停用档");

        verify(lifecycle).transition("T1", "FROZEN", "停用档");
    }

    @Test
    void propagatesStateMachineRejection() {
        TenantLifecycleService lifecycle = mock(TenantLifecycleService.class);
        org.mockito.Mockito.when(lifecycle.transition("T1", "CLOSED", null))
                .thenThrow(new BizException(CommonErrorCode.PARAM_MISSING, "注销原因必填"));
        TenantLifecycleApiImpl api = new TenantLifecycleApiImpl(lifecycle);

        assertThatThrownBy(() -> api.transitionTo("T1", "CLOSED", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("注销原因必填");
    }
}
