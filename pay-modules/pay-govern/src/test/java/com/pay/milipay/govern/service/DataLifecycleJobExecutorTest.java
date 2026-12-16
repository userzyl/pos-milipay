package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import com.pay.milipay.govern.service.DataLifecycleActionService;
import com.pay.milipay.govern.service.DataLifecycleGuardService;
import com.pay.milipay.govern.service.DataLifecycleJobExecutor;
import com.pay.milipay.govern.repository.TenantLifecycleRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** P0-1 / P1-13：T-LIFECYCLE 过作用域与审批后执行真实归档/清理/销毁。 */
class DataLifecycleJobExecutorTest {

    private TenantLifecycleRepository lifecycleWithDue(String tenantId) {
        TenantLifecycleRepository lifecycle = mock(TenantLifecycleRepository.class);
        TenantLifecyclePO po = new TenantLifecyclePO();
        po.tenantId = tenantId;
        po.purgeDueAt = LocalDateTime.now().minusDays(1);
        when(lifecycle.selectList(any())).thenReturn(List.of(po));
        return lifecycle;
    }

    @Test
    void due_tenant_runs_real_actions_after_guard_and_approval() {
        DataLifecycleGuardService guard = mock(DataLifecycleGuardService.class);
        DataLifecycleActionService action = mock(DataLifecycleActionService.class);
        when(action.archive("T1")).thenReturn(3);
        when(action.cleanup("T1")).thenReturn(2);
        when(action.destroy("T1")).thenReturn(5);

        DataLifecycleJobExecutor.Result result = new DataLifecycleJobExecutor(
                lifecycleWithDue("T1"), guard, action).execute(0);

        verify(guard).assertArchiveAllowed("T1");
        verify(guard).assertCleanupAllowed("T1");
        verify(guard).assertDestroyAllowed("T1");
        verify(action).assertDestroyApproved("T1");
        verify(action).archive("T1");
        verify(action).cleanup("T1");
        verify(action).destroy("T1");
        assertThat(result.fail()).isZero();
        assertThat(result.message()).contains("archived=3", "cleaned=2", "destroyed=5");
    }

    @Test
    void blocked_tenant_executes_no_action() {
        DataLifecycleGuardService guard = mock(DataLifecycleGuardService.class);
        Mockito.doThrow(new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "司法保全中"))
                .when(guard).assertCleanupAllowed("T1");
        DataLifecycleActionService action = mock(DataLifecycleActionService.class);

        DataLifecycleJobExecutor.Result result = new DataLifecycleJobExecutor(
                lifecycleWithDue("T1"), guard, action).execute(0);

        verify(action, never()).archive(any());
        verify(action, never()).cleanup(any());
        verify(action, never()).destroy(any());
        assertThat(result.fail()).isEqualTo(1);
    }
}
