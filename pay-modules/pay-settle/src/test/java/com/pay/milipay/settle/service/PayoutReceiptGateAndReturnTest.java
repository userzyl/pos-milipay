package com.pay.milipay.settle.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.settle.AccountFreezeApi;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.PayoutReceiptRepository;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.repository.model.PayoutReceiptPO;
import com.pay.milipay.settle.service.impl.PayoutServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * S07 P1-15/P1-16：markPaid 回单核对前置 + 退票处置闭环（不新增状态值）。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PayoutReceiptGateAndReturnTest {

    @Mock private PayoutOrderRepository payoutMapper;
    @Mock private PayoutReceiptRepository receiptRepository;
    @Mock private AccountFreezeApi freezeApi;
    @Mock private AlertApi alertApi;
    @Mock private ObjectProvider<AlertApi> alertProvider;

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

        when(freezeApi.refreezeInTransit(any(), any(), org.mockito.ArgumentMatchers.anyLong(),
                any())).thenReturn("FL1");
        when(freezeApi.settleInTransit(any(), any(), org.mockito.ArgumentMatchers.anyLong(),
                any())).thenReturn("FL2");

        ObjectProvider<AccountFreezeApi> freezeProvider = mock(ObjectProvider.class);
        when(freezeProvider.getIfAvailable()).thenReturn(freezeApi);

        payoutService = new PayoutServiceImpl(payoutMapper, mock(SettleService.class),
                providerOf(null), providerOf(null), providerOf(null), freezeProvider, template);
        ReflectionTestUtils.setField(payoutService, "payoutReceiptRepository", receiptRepository);
        when(alertProvider.getIfAvailable()).thenReturn(alertApi);
        when(alertApi.existsOpen(any(), any())).thenReturn(false);
        when(alertApi.raise(any(), any(), any()))
                .thenReturn(new AlertApi.Alert("AL1", AlertApi.LEVEL_P1,
                        PayoutServiceImpl.RULE_RETURNED_MANUAL, "PO1"));
        ReflectionTestUtils.setField(payoutService, "alertApiProvider", alertProvider);
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> providerOf(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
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

    private PayoutReceiptPO receipt(int matched) {
        PayoutReceiptPO po = new PayoutReceiptPO();
        po.tenantId = "T0001";
        po.payoutNo = "PO1";
        po.matched = matched;
        return po;
    }

    /** P1-15：matched=1 放行置 PAID。 */
    @Test
    void markPaid_passes_when_receipt_matched() {
        when(payoutMapper.selectOne(any())).thenReturn(submittedPayout());
        when(receiptRepository.selectByPayoutNo("T0001", "PO1")).thenReturn(receipt(1));

        PayoutOrderPO po = payoutService.markPaid("T0001", "PO1");

        assertThat(po.status).isEqualTo("PAID");
        verify(freezeApi).settleInTransit(eq("T0001"), eq("M0001"), eq(500L), eq("PO1"));
    }

    /** P1-15：无回单一律拒绝置 PAID。 */
    @Test
    void markPaid_rejected_when_receipt_missing() {
        when(payoutMapper.selectOne(any())).thenReturn(submittedPayout());
        when(receiptRepository.selectByPayoutNo("T0001", "PO1")).thenReturn(null);

        assertThatThrownBy(() -> payoutService.markPaid("T0001", "PO1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("回单未核对通过");
        verify(freezeApi, never()).settleInTransit(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
        verify(payoutMapper, never()).update(any(), any());
    }

    /** P1-15：回单未核对（matched=0）拒绝置 PAID。 */
    @Test
    void markPaid_rejected_when_receipt_unmatched() {
        when(payoutMapper.selectOne(any())).thenReturn(submittedPayout());
        when(receiptRepository.selectByPayoutNo("T0001", "PO1")).thenReturn(receipt(0));

        assertThatThrownBy(() -> payoutService.markPaid("T0001", "PO1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("回单未核对通过");
        verify(freezeApi, never()).settleInTransit(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
    }

    /** P1-15：fail-closed——回单仓储未装配时同样拒绝，不允许静默放行。 */
    @Test
    void markPaid_fails_closed_when_receipt_repository_missing() {
        when(payoutMapper.selectOne(any())).thenReturn(submittedPayout());
        ReflectionTestUtils.setField(payoutService, "payoutReceiptRepository", null);

        assertThatThrownBy(() -> payoutService.markPaid("T0001", "PO1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("回单仓储未装配");
    }

    /** P1-16：退票 → REJECTED + failure_type=RETURNED + manual_required=1 + 转人工告警。 */
    @Test
    void markReturned_sets_manual_required_and_raises_alert() {
        when(payoutMapper.selectOne(any())).thenReturn(submittedPayout());

        PayoutOrderPO po = payoutService.markReturned("T0001", "PO1", "BANK_RETURNED");

        assertThat(po.status).isEqualTo("REJECTED");
        assertThat(po.failureType).isEqualTo("RETURNED");
        assertThat(po.manualRequired).isEqualTo(1);
        verify(alertApi).raise(eq(AlertApi.LEVEL_P1),
                eq(PayoutServiceImpl.RULE_RETURNED_MANUAL), eq("PO1"));
        verify(freezeApi).refreezeInTransit(eq("T0001"), eq("M0001"), eq(500L), eq("PO1"));
    }

    /** P1-16：已存在同规则同对象未恢复告警时不重复上报。 */
    @Test
    void markReturned_skips_alert_when_open_exists() {
        when(payoutMapper.selectOne(any())).thenReturn(submittedPayout());
        when(alertApi.existsOpen(PayoutServiceImpl.RULE_RETURNED_MANUAL, "PO1")).thenReturn(true);

        payoutService.markReturned("T0001", "PO1", "BANK_RETURNED");

        assertThat(payoutService.require("T0001", "PO1").manualRequired).isEqualTo(1);
        verify(alertApi, never()).raise(any(), any(), any());
    }

    /** P1-16：告警契约未装配时不阻塞退票处置（manual_required 已持久化），不伪造成功。 */
    @Test
    void markReturned_succeeds_when_alert_api_unavailable() {
        when(payoutMapper.selectOne(any())).thenReturn(submittedPayout());
        when(alertProvider.getIfAvailable()).thenReturn(null);

        PayoutOrderPO po = payoutService.markReturned("T0001", "PO1", "BANK_RETURNED");

        assertThat(po.manualRequired).isEqualTo(1);
        verify(alertApi, never()).raise(any(), any(), any());
    }
}
