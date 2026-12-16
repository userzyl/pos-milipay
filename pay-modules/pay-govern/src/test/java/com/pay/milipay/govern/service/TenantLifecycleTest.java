package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import com.pay.milipay.govern.service.impl.TenantLifecycleServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import com.pay.milipay.govern.service.TenantLifecycleService;
import com.pay.milipay.govern.repository.TenantLifecycleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TenantLifecycleTest {

    @Mock private TenantLifecycleRepository mapper;

    private TenantLifecyclePO tenant(String status) {
        TenantLifecyclePO po = new TenantLifecyclePO();
        po.tenantId = "T1";
        po.status = status;
        po.version = 0;
        return po;
    }

    private TenantLifecycleService service(TenantLifecyclePO po) {
        when(mapper.selectOne(any())).thenReturn(po);
        when(mapper.update(any(), any())).thenReturn(1);
        return new TenantLifecycleServiceImpl(mapper);
    }

    @Test
    void trial_cannot_jump_to_frozen() {
        assertThatThrownBy(() -> service(tenant("TRIAL")).transition("T1", "FROZEN", "x"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void frozen_blocks_new_trade_but_allows_refund() {
        TenantLifecycleService s = service(tenant("FROZEN"));
        assertThat(s.newTradeAllowed("T1")).isFalse();
        assertThat(s.refundAllowed("T1")).isTrue();
    }

    @Test
    void arrears_to_active_clears_arrears() {
        TenantLifecyclePO po = tenant("ARREARS");
        po.arrearsSince = java.time.LocalDateTime.now().minusDays(3);
        TenantLifecyclePO after = service(po).transition("T1", "ACTIVE", "paid");
        assertThat(after.status).isEqualTo("ACTIVE");
        assertThat(after.arrearsSince).isNull();
    }

    @Test
    void close_requires_reason_and_sets_purge_due() {
        assertThatThrownBy(() -> service(tenant("ACTIVE")).transition("T1", "CLOSED", " "))
                .isInstanceOf(BizException.class);
        TenantLifecyclePO after = service(tenant("ACTIVE")).transition("T1", "CLOSED", "user request");
        assertThat(after.status).isEqualTo("CLOSED");
        assertThat(after.purgeDueAt).isNotNull();
    }
}
