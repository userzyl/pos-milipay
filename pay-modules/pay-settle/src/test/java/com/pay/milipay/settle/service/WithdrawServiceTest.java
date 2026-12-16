package com.pay.milipay.settle.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.settle.AccountFreezeApi;
import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountRepository;
import com.pay.milipay.settle.repository.WithdrawOrderRepository;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.AccountPO;
import com.pay.milipay.settle.repository.model.WithdrawOrderPO;
import com.pay.milipay.settle.service.impl.WithdrawServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V105 / §10.4：提现状态机（申请→双人复核→划付→回执，状态值对齐 payout）。
 * 只能提可提现余额；失败 <3 次可重试、第 3 次转人工 + P1 告警。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WithdrawServiceTest {

    private static final String TENANT = "T0001";
    private static final String MCH = "M0001";
    private static final String ACCOUNT = "A1";

    @Mock private WithdrawOrderRepository withdrawMapper;
    @Mock private AccountRepository accountMapper;
    @Mock private AccountBalanceRepository balanceMapper;
    @Mock private AccountFreezeApi freezeApi;
    @Mock private AlertApi alertApi;

    private WithdrawServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> c =
                    inv.getArgument(0);
            c.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());

        ObjectProvider<AccountFreezeApi> freezeProvider = mock(ObjectProvider.class);
        when(freezeProvider.getIfAvailable()).thenReturn(freezeApi);
        ObjectProvider<AlertApi> alertProvider = mock(ObjectProvider.class);
        when(alertProvider.getIfAvailable()).thenReturn(alertApi);
        when(alertApi.existsOpen(any(), any())).thenReturn(false);
        when(alertApi.raise(any(), any(), any())).thenReturn(
                new AlertApi.Alert("AL1", AlertApi.LEVEL_P1, WithdrawServiceImpl.RULE_RETRY_EXHAUSTED, "WD1"));
        when(freezeApi.withdrawInTransit(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenReturn("FL1");
        when(freezeApi.withdrawPaid(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenReturn("FL2");
        when(freezeApi.withdrawFailedRelease(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenReturn("FL3");

        service = new WithdrawServiceImpl(withdrawMapper, accountMapper, balanceMapper,
                freezeProvider, template);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "alertApiProvider", alertProvider);

        AccountPO account = new AccountPO();
        account.accountNo = ACCOUNT;
        account.ownerNo = MCH;
        when(accountMapper.selectOne(any())).thenReturn(account);
        when(balanceMapper.selectOne(any())).thenReturn(balance(1000L));
    }

    private AccountBalancePO balance(long available) {
        AccountBalancePO b = new AccountBalancePO();
        b.accountNo = ACCOUNT;
        b.tenantId = TENANT;
        b.available = available;
        return b;
    }

    /** 申请：可提现余额不足拒绝（只提 available，不含冻结与在途）；成功生成 DRAFT。 */
    @Test
    void create_checks_available_balance() {
        assertThatThrownBy(() -> service.create(TENANT, MCH, 2000L, ACCOUNT, "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("可提现余额不足");

        when(accountMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.create(TENANT, MCH, 500L, "A_OTHER", "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("提现账户与商户账户不一致");

        AccountPO account = new AccountPO();
        account.accountNo = ACCOUNT;
        account.ownerNo = MCH;
        when(accountMapper.selectOne(any())).thenReturn(account);
        WithdrawOrderPO po = service.create(TENANT, MCH, 500L, ACCOUNT, "U1");
        assertThat(po.status).isEqualTo("DRAFT");
        verify(withdrawMapper).insert(any());
    }

    /** 复核：双人且不得同人/申请人/同角色组；划付 available → in_transit。 */
    @Test
    void review_and_submit() {
        WithdrawOrderPO po = service.create(TENANT, MCH, 500L, ACCOUNT, "U1");
        when(withdrawMapper.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service.review(TENANT, po.withdrawNo, "U2", "U2", "OPS", "OPS"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("双人复核");

        service.review(TENANT, po.withdrawNo, "U2", "U3", "OPS", "FIN");
        assertThat(po.status).isEqualTo("REVIEWED");

        service.submit(TENANT, po.withdrawNo);
        assertThat(po.status).isEqualTo("SUBMITTED");
        verify(freezeApi).withdrawInTransit(eq(TENANT), eq(MCH), eq(500L), eq(po.withdrawNo));

        service.markPaid(TENANT, po.withdrawNo);
        assertThat(po.status).isEqualTo("PAID");
        verify(freezeApi).withdrawPaid(eq(TENANT), eq(MCH), eq(500L), eq(po.withdrawNo));
    }

    /** 失败 <3 次回 REVIEWED 可重试；第 3 次转人工 + P1 告警。 */
    @Test
    void failed_retry_then_manual() {
        WithdrawOrderPO po = service.create(TENANT, MCH, 500L, ACCOUNT, "U1");
        when(withdrawMapper.selectOne(any())).thenReturn(po);

        po.status = "SUBMITTED";
        service.markFailed(TENANT, po.withdrawNo, "CHANNEL_FAILED");
        assertThat(po.status).isEqualTo("REVIEWED");
        assertThat(po.failCount).isEqualTo(1);

        po.status = "SUBMITTED";
        service.markFailed(TENANT, po.withdrawNo, "CHANNEL_FAILED");
        assertThat(po.status).isEqualTo("REVIEWED");

        po.status = "SUBMITTED";
        service.markFailed(TENANT, po.withdrawNo, "CHANNEL_FAILED");
        assertThat(po.status).isEqualTo("REJECTED");
        assertThat(po.manualRequired).isEqualTo(1);
        verify(freezeApi, times(3)).withdrawFailedRelease(eq(TENANT), eq(MCH), eq(500L), eq(po.withdrawNo));
        verify(alertApi).raise(eq(AlertApi.LEVEL_P1), eq(WithdrawServiceImpl.RULE_RETRY_EXHAUSTED),
                eq(po.withdrawNo));
    }
}
