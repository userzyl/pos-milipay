package com.pay.milipay.settle.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.settle.AccountFreezeApi;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.service.impl.PayoutServiceImpl;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V105 / §10.3：划付失败重试 3 次转人工——1/2 次失败回 REVIEWED 可重新提交，
 * 第 3 次失败 REJECTED + manual_required=1 + P1 告警 PAYOUT_RETRY_EXHAUSTED（不新增状态值）。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PayoutRetryExhaustedTest {

    @Mock private PayoutOrderRepository payoutMapper;
    @Mock private AccountFreezeApi freezeApi;
    @Mock private AlertApi alertApi;
    @Mock private ObjectProvider<AlertApi> alertProvider;

    private com.pay.milipay.contracts.risk.RiskApi riskApi = mock(com.pay.milipay.contracts.risk.RiskApi.class);

    private PayoutServiceImpl payoutService;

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

        when(freezeApi.refreezeInTransit(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenReturn("FL1");
        when(freezeApi.payoutFromFrozen(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenReturn("FL2");

        ObjectProvider<AccountFreezeApi> freezeProvider = mock(ObjectProvider.class);
        when(freezeProvider.getIfAvailable()).thenReturn(freezeApi);

        payoutService = new PayoutServiceImpl(payoutMapper, mock(SettleService.class),
                providerOf(riskApi), providerOf(null), providerOf(null), freezeProvider, template);
        when(alertProvider.getIfAvailable()).thenReturn(alertApi);
        when(alertApi.existsOpen(any(), any())).thenReturn(false);
        when(alertApi.raise(any(), any(), any())).thenReturn(
                new AlertApi.Alert("AL1", AlertApi.LEVEL_P1, PayoutServiceImpl.RULE_RETRY_EXHAUSTED, "PO1"));
        org.springframework.test.util.ReflectionTestUtils.setField(payoutService, "alertApiProvider", alertProvider);
        when(riskApi.underLegalHold(any())).thenReturn(false);
    }

    private PayoutOrderPO submittedPayout() {
        PayoutOrderPO po = new PayoutOrderPO();
        po.id = 1L;
        po.payoutNo = "PO1";
        po.tenantId = "T0001";
        po.settleNo = "SO1";
        po.mchNo = "M0001";
        po.accountNo = "A1";
        po.amount = 500L;
        po.createdBy = "U1";
        po.status = "SUBMITTED";
        return po;
    }

    /** 第 1/2 次失败：回 REVIEWED（已复核，可直接重新提交重试），不触发告警。 */
    @Test
    void markFailed_within_retry_keeps_retryable() {
        when(payoutMapper.selectOne(any())).thenReturn(submittedPayout());

        PayoutOrderPO first = payoutService.markFailed("T0001", "PO1", "CHANNEL_FAILED");
        assertThat(first.status).isEqualTo("REVIEWED");
        assertThat(first.failCount).isEqualTo(1);
        assertThat(first.manualRequired).isNull();

        // 直接重新提交（不需重新复核）成功 → SUBMITTED。
        when(payoutMapper.selectOne(any())).thenReturn(first);
        PayoutOrderPO resubmitted = payoutService.submit("T0001", "PO1");
        assertThat(resubmitted.status).isEqualTo("SUBMITTED");
        verify(freezeApi).payoutFromFrozen("T0001", "M0001", 500L, "PO1");

        // 第 2 次失败仍可重试。
        resubmitted.status = "SUBMITTED";
        when(payoutMapper.selectOne(any())).thenReturn(resubmitted);
        PayoutOrderPO second = payoutService.markFailed("T0001", "PO1", "CHANNEL_FAILED");
        assertThat(second.status).isEqualTo("REVIEWED");
        assertThat(second.failCount).isEqualTo(2);
        verify(alertApi, times(0)).raise(any(), any(), any());
    }

    /** 第 3 次失败：REJECTED + manual_required=1 + P1 告警 PAYOUT_RETRY_EXHAUSTED，不再自动重试。 */
    @Test
    void markFailed_third_failure_goes_manual() {
        PayoutOrderPO po = submittedPayout();
        po.failCount = 2;
        when(payoutMapper.selectOne(any())).thenReturn(po);

        PayoutOrderPO result = payoutService.markFailed("T0001", "PO1", "CHANNEL_FAILED");

        assertThat(result.status).isEqualTo("REJECTED");
        assertThat(result.failCount).isEqualTo(3);
        assertThat(result.manualRequired).isEqualTo(1);
        verify(alertApi).raise(eq(AlertApi.LEVEL_P1), eq(PayoutServiceImpl.RULE_RETRY_EXHAUSTED), eq("PO1"));

        // 终态后不能再提交重试（仅 REVIEWED 可提交）。
        when(payoutMapper.selectOne(any())).thenReturn(result);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> payoutService.submit("T0001", "PO1"))
                .isInstanceOf(BizException.class);
    }

    /** 同规则同对象已有未恢复告警时不重复上报。 */
    @Test
    void markFailed_does_not_duplicate_alert() {
        PayoutOrderPO po = submittedPayout();
        po.failCount = 2;
        when(payoutMapper.selectOne(any())).thenReturn(po);
        when(alertApi.existsOpen(PayoutServiceImpl.RULE_RETRY_EXHAUSTED, "PO1")).thenReturn(true);

        payoutService.markFailed("T0001", "PO1", "CHANNEL_FAILED");

        assertThat(po.manualRequired).isEqualTo(1);
        verify(alertApi, times(0)).raise(any(), any(), any());
    }

    /** 退票强制转人工：不占重试次数，第 1 次失败即 REJECTED + RETURNED 告警。 */
    @Test
    void markReturned_forces_manual_on_first_failure() {
        when(payoutMapper.selectOne(any())).thenReturn(submittedPayout());
        when(alertApi.raise(any(), any(), any())).thenReturn(
                new AlertApi.Alert("AL2", AlertApi.LEVEL_P1, PayoutServiceImpl.RULE_RETURNED_MANUAL, "PO1"));

        PayoutOrderPO po = payoutService.markReturned("T0001", "PO1", "BANK_RETURNED");

        assertThat(po.status).isEqualTo("REJECTED");
        assertThat(po.failureType).isEqualTo("RETURNED");
        assertThat(po.manualRequired).isEqualTo(1);
        assertThat(po.failCount).isEqualTo(1);
        verify(alertApi).raise(eq(AlertApi.LEVEL_P1), eq(PayoutServiceImpl.RULE_RETURNED_MANUAL), eq("PO1"));
        verify(alertApi, times(0)).raise(any(), any(), eq(PayoutServiceImpl.RULE_RETRY_EXHAUSTED));
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> providerOf(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
