package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.domain.lifecycle.DegradeLevel;
import com.pay.milipay.govern.repository.TenantDegradeLevelRepository;
import com.pay.milipay.govern.repository.TenantDegradeLogRepository;
import com.pay.milipay.govern.repository.TenantLifecycleRepository;
import com.pay.milipay.govern.repository.model.TenantDegradeLevelPO;
import com.pay.milipay.govern.repository.model.TenantDegradeLogPO;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import com.pay.milipay.govern.service.impl.TenantLifecycleServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * §14.2 / B-20：停机档位落到服务层后的三条纪律。
 *
 * <p>① 系统可自动升到 L3，升 L4 必须人工确认；② 缴费入账即降档；
 * ③ 每次升降档写一条不可修改记录。另加两条：L4 才停新下单、退款永不拦。</p>
 */
class TenantDegradeServiceTest {

    private TenantLifecycleRepository lifecycleRepository;
    private TenantDegradeLevelRepository degradeRepository;
    private TenantDegradeLogRepository logRepository;
    private TenantLifecycleService service;

    @BeforeEach
    void setUp() {
        lifecycleRepository = mock(TenantLifecycleRepository.class);
        degradeRepository = mock(TenantDegradeLevelRepository.class);
        logRepository = mock(TenantDegradeLogRepository.class);
        service = new TenantLifecycleServiceImpl(lifecycleRepository, null, null,
                degradeRepository, logRepository);

        TenantLifecyclePO po = new TenantLifecyclePO();
        po.tenantId = "T1";
        po.status = "ARREARS";
        po.version = 0;
        when(lifecycleRepository.selectOne(any())).thenReturn(po);
        when(degradeRepository.insert(any())).thenReturn(1);
        when(degradeRepository.updateById(any())).thenReturn(1);
        when(logRepository.insert(any())).thenReturn(1);
    }

    private void givenCurrentLevel(String level) {
        TenantDegradeLevelPO po = new TenantDegradeLevelPO();
        po.tenantId = "T1";
        po.level = level;
        po.overdueDays = 0;
        po.version = 0;
        when(degradeRepository.selectOne(any())).thenReturn(po);
    }

    @Test
    void noRecordMeansL0() {
        when(degradeRepository.selectOne(any())).thenReturn(null);

        assertThat(service.currentDegrade("T1").level()).isEqualTo(DegradeLevel.L0);
    }

    @Test
    void autoUpgradeToL3IsAllowed() {
        when(degradeRepository.selectOne(any())).thenReturn(null);

        TenantLifecycleService.DegradeView view = service.applyDegrade("T1", 20, false, "SYSTEM");

        assertThat(view.level()).isEqualTo(DegradeLevel.L3);
    }

    @Test
    void autoUpgradeToL4IsRejectedWithoutManualConfirm() {
        // 第 3114 行：升 L4 必须人工确认
        givenCurrentLevel("L3");

        assertThatThrownBy(() -> service.applyDegrade("T1", 40, false, "SYSTEM"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("升 L4 必须人工确认");
    }

    @Test
    void autoUpgradeToL4SucceedsWithManualConfirm() {
        givenCurrentLevel("L3");

        TenantLifecycleService.DegradeView view = service.applyDegrade("T1", 40, true, "u1");

        assertThat(view.level()).isEqualTo(DegradeLevel.L4);
        assertThat(view.manualConfirmed()).isTrue();
    }

    @Test
    void everyLevelChangeWritesAnImmutableLog() {
        givenCurrentLevel("L1");

        service.applyDegrade("T1", 20, false, "SYSTEM");

        org.mockito.Mockito.verify(logRepository).insert(any(TenantDegradeLogPO.class));
    }

    @Test
    void sameLevelDoesNotWriteLogAgain() {
        givenCurrentLevel("L3");

        service.applyDegrade("T1", 20, false, "SYSTEM");

        org.mockito.Mockito.verify(logRepository, org.mockito.Mockito.never())
                .insert(any(TenantDegradeLogPO.class));
    }

    @Test
    void paymentRestoresToL0() {
        givenCurrentLevel("L3");

        TenantLifecycleService.DegradeView view = service.restoreOnPayment("T1", "u1");

        assertThat(view.level()).isEqualTo(DegradeLevel.L0);
        org.mockito.Mockito.verify(logRepository).insert(any(TenantDegradeLogPO.class));
    }

    @Test
    void paymentWhenAlreadyL0IsNoop() {
        givenCurrentLevel("L0");

        service.restoreOnPayment("T1", "u1");

        org.mockito.Mockito.verify(logRepository, org.mockito.Mockito.never())
                .insert(any(TenantDegradeLogPO.class));
    }

    @Test
    void l4BlocksNewTrade() {
        givenCurrentLevel("L4");

        assertThat(service.newTradeAllowed("T1")).isFalse();
    }

    @Test
    void l3StillAllowsNewTrade() {
        // 第 3112 行：L3 刻意不停交易
        givenCurrentLevel("L3");

        assertThat(service.newTradeAllowed("T1")).isTrue();
    }

    @Test
    void l1StopsNothing() {
        givenCurrentLevel("L1");

        assertThat(service.newTradeAllowed("T1")).isTrue();
    }

    @Test
    void refundIsAlwaysAllowed() {
        for (String level : new String[]{"L0", "L1", "L2", "L3", "L4"}) {
            givenCurrentLevel(level);
            assertThat(service.refundAllowed("T1")).as("%s 退款必须可用", level).isTrue();
        }
    }
}
