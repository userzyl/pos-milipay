package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import com.pay.milipay.govern.service.impl.LimitPolicyServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.limit.LimitPolicyApi;
import com.pay.milipay.govern.repository.model.LimitPolicyPO;
import com.pay.milipay.govern.repository.LimitPolicyRepository;
import com.pay.milipay.govern.service.LimitPolicyService;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** P1-12 / N3-P1-5：监管/渠道限额查询直接单测。 */
class LimitPolicyServiceTest {

    private final LimitPolicyRepository mapper = mock(LimitPolicyRepository.class);

    @Test
    void regulator_limits_are_read_from_active_latest_row() {
        LimitPolicyPO po = new LimitPolicyPO();
        po.scopeType = "REGULATOR";
        po.scopeRef = "GLOBAL";
        po.singleLimit = 100_000L;
        po.dailyLimit = 1_000_000L;
        po.monthlyLimit = 10_000_000L;
        po.status = "ACTIVE";
        po.effectiveFrom = LocalDateTime.now().minusDays(1);
        when(mapper.selectOne(any())).thenReturn(po);

        Optional<LimitPolicyApi.Limits> limits = new LimitPolicyServiceImpl(mapper).regulatorLimits();

        assertThat(limits).isPresent();
        assertThat(limits.get().singleLimit()).isEqualTo(100_000L);
        assertThat(limits.get().dailyLimit()).isEqualTo(1_000_000L);
    }

    @Test
    void channel_limits_are_scoped_by_channel_code() {
        when(mapper.selectOne(any())).thenReturn(null);

        assertThat(new LimitPolicyServiceImpl(mapper).channelLimits("WXPAY")).isEmpty();
        assertThat(new LimitPolicyServiceImpl(mapper).channelLimits(null)).isEmpty();
    }
}
