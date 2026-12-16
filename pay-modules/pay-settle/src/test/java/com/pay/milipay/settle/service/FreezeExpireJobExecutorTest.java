package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.settle.repository.AccountFlowRepository;
import com.pay.milipay.settle.repository.AccountRepository;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.model.AccountFlowPO;
import com.pay.milipay.settle.repository.model.AccountPO;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V105 / §10.1：冻结到期巡检 T-FREEZE-EXPIRE——到期冻结解冻回 available，
 * 幂等凭证 ref_no=FZ-REL:{flowId}；在途划付占用时暂缓；受阻落 P1 告警。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FreezeExpireJobExecutorTest {

    @Mock private AccountFlowRepository flowMapper;
    @Mock private AccountRepository accountMapper;
    @Mock private AccountFreezeService freezeService;
    @Mock private PayoutOrderRepository payoutMapper;
    @Mock private AlertApi alertApi;

    private FreezeExpireJobExecutor executor;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ObjectProvider<PayoutOrderRepository> payoutProvider = mock(ObjectProvider.class);
        when(payoutProvider.getIfAvailable()).thenReturn(payoutMapper);
        ObjectProvider<AlertApi> alertProvider = mock(ObjectProvider.class);
        when(alertProvider.getIfAvailable()).thenReturn(alertApi);
        when(alertApi.existsOpen(any(), any())).thenReturn(false);
        when(alertApi.raise(any(), any(), any())).thenReturn(
                new AlertApi.Alert("AL1", AlertApi.LEVEL_P1, FreezeExpireJobExecutor.RULE_BLOCKED, "FL1"));
        when(freezeService.release(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenReturn("FL-REL");
        executor = new FreezeExpireJobExecutor(flowMapper, accountMapper, freezeService,
                payoutProvider, alertProvider);
    }

    private AccountFlowPO expiredFlow(long id, String tenantId, String accountNo, long amount, String refNo) {
        AccountFlowPO flow = new AccountFlowPO();
        flow.id = id;
        flow.flowNo = "FL" + id;
        flow.tenantId = tenantId;
        flow.accountNo = accountNo;
        flow.bizType = "REFUND_FREEZE";
        flow.amount = amount;
        flow.refNo = refNo;
        flow.freezeExpiresAt = LocalDateTime.now().minusDays(1);
        return flow;
    }

    /** 到期冻结解冻：release 以 FZ-REL:{flowId} 为幂等 ref_no，并落汇总 P2 告警。 */
    @Test
    void execute_releases_expired_freeze() {
        AccountFlowPO flow = expiredFlow(5L, "T0001", "A1", 300L, "SO1");
        when(flowMapper.selectList(any())).thenReturn(List.of(flow));
        when(flowMapper.selectCount(any())).thenReturn(0L);
        AccountPO account = new AccountPO();
        account.accountNo = "A1";
        account.ownerNo = "M0001";
        when(accountMapper.selectOne(any())).thenReturn(account);
        when(payoutMapper.selectCount(any())).thenReturn(0L);

        var result = executor.execute(1);

        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
        verify(freezeService).release("T0001", "M0001", 300L, "FZ-REL:5");
        verify(alertApi).raise(eq(AlertApi.LEVEL_P2), eq(FreezeExpireJobExecutor.RULE_RELEASED), any());
    }

    /** 已存在 FZ-REL 释放流水 → 跳过（幂等），不再 release。 */
    @Test
    void execute_skips_already_released() {
        AccountFlowPO flow = expiredFlow(6L, "T0001", "A1", 300L, "SO1");
        when(flowMapper.selectList(any())).thenReturn(List.of(flow));
        when(flowMapper.selectCount(any())).thenReturn(1L);

        var result = executor.execute(1);

        assertThat(result.success()).isTrue();
        verify(freezeService, never()).release(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
    }

    /** 冻结仍被在途划付单占用 → 暂缓（held），不释放也不告警。 */
    @Test
    void execute_holds_when_payout_in_flight() {
        AccountFlowPO flow = expiredFlow(7L, "T0001", "A1", 300L, "SO1");
        when(flowMapper.selectList(any())).thenReturn(List.of(flow));
        when(flowMapper.selectCount(any())).thenReturn(0L);
        PayoutOrderPO payout = new PayoutOrderPO();
        when(payoutMapper.selectCount(any())).thenReturn(1L);

        var result = executor.execute(1);

        assertThat(result.success()).isTrue();
        verify(freezeService, never()).release(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
        verify(alertApi, never()).raise(any(), any(), any());
    }

    /** 释放受阻（如冻结余额已被消耗）→ 计 failed + P1 告警。 */
    @Test
    void execute_alerts_when_release_blocked() {
        AccountFlowPO flow = expiredFlow(8L, "T0001", "A1", 300L, "SO1");
        when(flowMapper.selectList(any())).thenReturn(List.of(flow));
        when(flowMapper.selectCount(any())).thenReturn(0L);
        AccountPO account = new AccountPO();
        account.accountNo = "A1";
        account.ownerNo = "M0001";
        when(accountMapper.selectOne(any())).thenReturn(account);
        when(payoutMapper.selectCount(any())).thenReturn(0L);
        when(freezeService.release(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenThrow(new com.pay.milipay.common.error.BizException(
                        com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION, "冻结余额不足"));

        var result = executor.execute(1);

        assertThat(result.success()).isFalse();
        assertThat(result.fail()).isEqualTo(1);
        verify(alertApi).raise(eq(AlertApi.LEVEL_P1), eq(FreezeExpireJobExecutor.RULE_BLOCKED), eq("FL8"));
    }
}
