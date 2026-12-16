package com.pay.milipay.settle.service;

import com.pay.milipay.settle.*;
import com.pay.milipay.settle.service.*;
import com.pay.milipay.settle.repository.*;
import com.pay.milipay.settle.repository.model.*;

import com.pay.milipay.settle.service.impl.SettleServiceImpl;

import com.pay.milipay.settle.service.impl.PayoutServiceImpl;

import com.pay.milipay.settle.service.impl.LedgerServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountFlowRepository;
import com.pay.milipay.settle.repository.EntryRepository;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.SettleOrderRepository;
import com.pay.milipay.settle.repository.VoucherRepository;
import com.pay.milipay.settle.service.LedgerService;
import com.pay.milipay.settle.service.PayoutService;
import com.pay.milipay.settle.service.SettleService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SettleCoreTest {

    @Mock private AccountBalanceRepository balanceMapper;
    @Mock private AccountFlowRepository flowMapper;
    @Mock private VoucherRepository voucherMapper;
    @Mock private EntryRepository entryMapper;
    @Mock private SettleOrderRepository settleMapper;
    @Mock private PayoutOrderRepository payoutMapper;

    private TransactionTemplate template;
    private LedgerService ledger;
    private SettleService settleService;
    private PayoutService payoutService;

    @BeforeEach
    void setUp() {
        template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> c =
                    inv.getArgument(0);
            c.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        ledger = new LedgerServiceImpl(balanceMapper, flowMapper, voucherMapper, entryMapper, template,
                adjustProvider());
        com.pay.milipay.contracts.risk.RiskApi risk = mock(com.pay.milipay.contracts.risk.RiskApi.class);
        when(risk.underLegalHold(any(com.pay.milipay.contracts.risk.RiskApi.HoldScope.class)))
                .thenReturn(false);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> riskProvider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(riskProvider.getIfAvailable()).thenReturn(risk);
        com.pay.milipay.contracts.recon.ReconApi recon = mock(com.pay.milipay.contracts.recon.ReconApi.class);
        when(recon.settlementReadiness(any(), any(), any()))
                .thenReturn(new com.pay.milipay.contracts.recon.ReconApi.SettlementReadiness(0, 0, true));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.recon.ReconApi> reconProvider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(reconProvider.getIfAvailable()).thenReturn(recon);
        com.pay.milipay.contracts.settle.AccountFreezeApi freezeApi =
                mock(com.pay.milipay.contracts.settle.AccountFreezeApi.class);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi> freezeProvider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(freezeProvider.getIfAvailable()).thenReturn(freezeApi);
        settleService = new SettleServiceImpl(settleMapper, ledger, riskProvider, reconProvider,
                freezeProvider, template);
        com.pay.milipay.contracts.merchant.MerchantQueryApi merchant =
                mock(com.pay.milipay.contracts.merchant.MerchantQueryApi.class);
        when(merchant.payoutAccountValid(any(), any())).thenReturn(true);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.merchant.MerchantQueryApi> merchantProvider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(merchantProvider.getIfAvailable()).thenReturn(merchant);
        payoutService = new PayoutServiceImpl(payoutMapper, settleService, riskProvider, reconProvider,
                merchantProvider, null);
        when(voucherMapper.selectOne(any())).thenReturn(null);
    }

    private AccountBalancePO balance(long available) {
        AccountBalancePO po = new AccountBalancePO();
        po.accountNo = "A1";
        po.tenantId = "T0001";
        po.available = available;
        po.frozen = 0L;
        po.inTransit = 0L;
        po.balance = available;
        return po;
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.recon.AdjustOrderApi>
            adjustProvider() {
        com.pay.milipay.contracts.recon.AdjustOrderApi adjustApi =
                mock(com.pay.milipay.contracts.recon.AdjustOrderApi.class);
        when(adjustApi.requireReviewed(any())).thenReturn(
                new com.pay.milipay.contracts.recon.AdjustOrderApi.AdjustSnapshot(
                        "ADJ1", "T0001", "REVIEWED", 100L, "R001", "U2", "U3", null));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.recon.AdjustOrderApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(adjustApi);
        return provider;
    }

    private LedgerService.PostCommand post(long amount) {
        return new LedgerService.PostCommand("T0001", "SETTLE", "REF1", "U1", null,
                List.of(new LedgerService.Leg("A1", "1001", LedgerService.Direction.OUT, amount),
                        new LedgerService.Leg("A2", "2001", LedgerService.Direction.IN, amount)));
    }

    @Test
    void unbalanced_voucher_is_rejected() {
        LedgerService.PostCommand cmd = new LedgerService.PostCommand("T0001", "SETTLE", "REF1", "U1",
                null, List.of(new LedgerService.Leg("A1", "1001", LedgerService.Direction.OUT, 100),
                        new LedgerService.Leg("A2", "2001", LedgerService.Direction.IN, 90)));

        assertThatThrownBy(() -> ledger.post(cmd)).isInstanceOf(BizException.class)
                .hasMessageContaining("借贷不平");
    }

    @Test
    void insufficient_balance_rolls_back() {
        when(balanceMapper.selectOne(any())).thenReturn(balance(50));

        assertThatThrownBy(() -> ledger.post(post(100))).isInstanceOf(BizException.class)
                .hasMessageContaining("余额不足");
        verify(flowMapper, org.mockito.Mockito.never()).insert(any(com.pay.milipay.settle.repository.model.AccountFlowPO.class));
    }

    @Test
    void gl_only_voucher_writes_entries_without_touching_balance() {
        LedgerService.PostCommand cmd = new LedgerService.PostCommand("T0001", "PAY_IN", "P1", "SYSTEM",
                null, List.of(LedgerService.Leg.gl("1101", LedgerService.Direction.IN, 100),
                        LedgerService.Leg.gl("2001", LedgerService.Direction.OUT, 100)));

        LedgerService.PostResult result = ledger.post(cmd);

        assertThat(result.totalFen()).isEqualTo(100);
        verify(flowMapper, org.mockito.Mockito.never())
                .insert(any(com.pay.milipay.settle.repository.model.AccountFlowPO.class));
        verify(balanceMapper, org.mockito.Mockito.never()).update(any(), any());
        verify(entryMapper, org.mockito.Mockito.times(2))
                .insert(any(com.pay.milipay.settle.repository.model.EntryPO.class));
    }

    @Test
    void gl_only_voucher_must_balance_on_gl_legs() {
        LedgerService.PostCommand cmd = new LedgerService.PostCommand("T0001", "PAY_IN", "P2", "SYSTEM",
                null, List.of(LedgerService.Leg.gl("1101", LedgerService.Direction.IN, 100),
                        LedgerService.Leg.gl("2001", LedgerService.Direction.OUT, 90)));

        assertThatThrownBy(() -> ledger.post(cmd)).isInstanceOf(BizException.class)
                .hasMessageContaining("借贷不平");
    }

    @Test
    void mixed_voucher_updates_fund_leg_and_posts_all_entries() {
        when(balanceMapper.selectOne(any())).thenReturn(balance(1000));
        LedgerService.PostCommand cmd = new LedgerService.PostCommand("T0001", "PAY_IN", "P3", "SYSTEM",
                null, List.of(new LedgerService.Leg("A1", "2001", LedgerService.Direction.IN, 98,
                                false, LedgerService.EntrySide.CREDIT),
                        LedgerService.Leg.gl("1101", LedgerService.Direction.IN, 100,
                                LedgerService.EntrySide.DEBIT),
                        LedgerService.Leg.gl("4001", LedgerService.Direction.OUT, 2,
                                LedgerService.EntrySide.CREDIT)));

        ledger.post(cmd);

        verify(flowMapper, org.mockito.Mockito.times(1))
                .insert(any(com.pay.milipay.settle.repository.model.AccountFlowPO.class));
        verify(balanceMapper, org.mockito.Mockito.times(1)).update(any(), any());
        verify(entryMapper, org.mockito.Mockito.times(3))
                .insert(any(com.pay.milipay.settle.repository.model.EntryPO.class));
    }

    @Test
    void balanced_post_writes_flow_and_entry_and_updates_balance() {
        when(balanceMapper.selectOne(any())).thenReturn(balance(1000));

        LedgerService.PostResult result = ledger.post(post(100));

        assertThat(result.totalFen()).isEqualTo(100);
        verify(flowMapper, org.mockito.Mockito.times(2)).insert(any(com.pay.milipay.settle.repository.model.AccountFlowPO.class));
        verify(entryMapper, org.mockito.Mockito.times(2)).insert(any(com.pay.milipay.settle.repository.model.EntryPO.class));
        verify(voucherMapper).insert(any(com.pay.milipay.settle.repository.model.VoucherPO.class));
        verify(balanceMapper, org.mockito.Mockito.times(2)).update(any(), any());
    }

    @Test
    void unknown_account_code_is_rejected_before_any_write() {
        LedgerService.PostCommand cmd = new LedgerService.PostCommand("T0001", "SETTLE", "REF1", "U1",
                null, List.of(new LedgerService.Leg("A1", "9999", LedgerService.Direction.OUT, 100),
                        new LedgerService.Leg("A2", "2001", LedgerService.Direction.IN, 100)));

        assertThatThrownBy(() -> ledger.post(cmd)).isInstanceOf(BizException.class)
                .hasMessageContaining("表外会计科目");
        verify(flowMapper, org.mockito.Mockito.never()).insert(any(com.pay.milipay.settle.repository.model.AccountFlowPO.class));
        verify(entryMapper, org.mockito.Mockito.never()).insert(any(com.pay.milipay.settle.repository.model.EntryPO.class));
    }

    @Test
    void adjust_without_reason_or_reviewer_is_rejected_before_any_write() {
        LedgerService.PostCommand cmd = new LedgerService.PostCommand("T0001", "ADJUST", "ADJ1", "U1",
                null, List.of(new LedgerService.Leg("A1", "1001", LedgerService.Direction.OUT, 100),
                        new LedgerService.Leg("A2", "2001", LedgerService.Direction.IN, 100)),
                null, null);

        assertThatThrownBy(() -> ledger.post(cmd)).isInstanceOf(BizException.class)
                .hasMessageContaining("原因码");
        verify(flowMapper, org.mockito.Mockito.never())
                .insert(any(com.pay.milipay.settle.repository.model.AccountFlowPO.class));
    }

    @Test
    void adjust_reviewer_must_differ_from_operator() {
        LedgerService.PostCommand cmd = new LedgerService.PostCommand("T0001", "ADJUST", "ADJ1", "U1",
                null, List.of(new LedgerService.Leg("A1", "1001", LedgerService.Direction.OUT, 100),
                        new LedgerService.Leg("A2", "2001", LedgerService.Direction.IN, 100)),
                "R001", "U1");

        assertThatThrownBy(() -> ledger.post(cmd)).isInstanceOf(BizException.class)
                .hasMessageContaining("复核人");
    }

    @Test
    void adjust_writes_reason_and_reviewer_to_flow() {
        when(balanceMapper.selectOne(any())).thenReturn(balance(1000));
        LedgerService.PostCommand cmd = new LedgerService.PostCommand("T0001", "ADJUST", "ADJ1", "U1",
                null, List.of(new LedgerService.Leg("A1", "1001", LedgerService.Direction.OUT, 100),
                        new LedgerService.Leg("A2", "2001", LedgerService.Direction.IN, 100)),
                "R001", "U2");

        ledger.post(cmd);

        org.mockito.ArgumentCaptor<com.pay.milipay.settle.repository.model.AccountFlowPO> captor =
                org.mockito.ArgumentCaptor.forClass(
                        com.pay.milipay.settle.repository.model.AccountFlowPO.class);
        verify(flowMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(f -> {
            assertThat(f.reasonCode).isEqualTo("R001");
            assertThat(f.reviewer).isEqualTo("U2");
        });
    }

    @Test
    void adjust_amount_mismatch_is_rejected_before_write() {
        LedgerService.PostCommand cmd = new LedgerService.PostCommand("T0001", "ADJUST", "ADJ1", "U1",
                null, List.of(new LedgerService.Leg("A1", "1001", LedgerService.Direction.OUT, 90),
                        new LedgerService.Leg("A2", "2001", LedgerService.Direction.IN, 90)),
                "R001", "U2");

        assertThatThrownBy(() -> ledger.post(cmd)).isInstanceOf(BizException.class)
                .hasMessageContaining("调账金额与分录不一致");
        verify(flowMapper, org.mockito.Mockito.never())
                .insert(any(com.pay.milipay.settle.repository.model.AccountFlowPO.class));
    }

    @Test
    void settle_formula_uses_17t_five_items() {
        // 毛 100.00 − 手续费 0.60 − 退款 10.00 − 已分账 30.00 − 罚没/欠费 2.00 = 57.40
        SettleOrderPO po = settleService.calculate(new SettleService.CalculateCommand(
                "T0001", "202612", "T1", 10000, 60, 1000, 3000, 200, "M0001"));

        assertThat(po.net).isEqualTo(5740);
        assertThat(po.splitAmount).isEqualTo(3000);
        assertThat(po.penaltyAndArrears).isEqualTo(200);
        assertThat(po.adjustAmt).isNull();
        verify(settleMapper).insert(any(SettleOrderPO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void settlement_is_blocked_when_recon_has_open_diffs() {
        com.pay.milipay.contracts.recon.ReconApi recon = mock(com.pay.milipay.contracts.recon.ReconApi.class);
        when(recon.settlementReadiness(any(), any(), any()))
                .thenReturn(new com.pay.milipay.contracts.recon.ReconApi.SettlementReadiness(2, 0, true));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.recon.ReconApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(recon);
        SettleService guarded = new SettleServiceImpl(settleMapper, ledger,
                riskProvider(false), provider);

        assertThatThrownBy(() -> guarded.calculate(new SettleService.CalculateCommand(
                "T0001", "202612", "T1", 10000, 60, 1000, 3000, 200, "M0001")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("差异");
    }

    @Test
    @SuppressWarnings("unchecked")
    void settlement_is_blocked_when_balance_identity_breaks() {
        com.pay.milipay.contracts.recon.ReconApi recon = mock(com.pay.milipay.contracts.recon.ReconApi.class);
        when(recon.settlementReadiness(any(), any(), any()))
                .thenReturn(new com.pay.milipay.contracts.recon.ReconApi.SettlementReadiness(0, 0, true));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.recon.ReconApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(recon);
        com.pay.milipay.settle.repository.model.AccountBalancePO broken =
                new com.pay.milipay.settle.repository.model.AccountBalancePO();
        broken.accountNo = "A1";
        broken.balance = 100L;
        broken.available = 10L;
        broken.frozen = 10L;
        broken.inTransit = 10L;
        when(balanceMapper.selectList(any())).thenReturn(List.of(broken));
        SettleService guarded = new SettleServiceImpl(settleMapper, ledger,
                riskProvider(false), provider);

        assertThatThrownBy(() -> guarded.calculate(new SettleService.CalculateCommand(
                "T0001", "202612", "T1", 10000, 60, 1000, 3000, 200, "M0001")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("恒等式");
    }

    @Test
    void settlement_fails_closed_when_freeze_provider_missing() {
        SettleService noFreeze = new SettleServiceImpl(settleMapper, ledger, riskProvider(false),
                reconProviderReady(), null, template);

        assertThatThrownBy(() -> noFreeze.calculate(new SettleService.CalculateCommand(
                "T0001", "202612", "T1", 10000, 60, 1000, 3000, 200, "M0001")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("冻结服务不可用");
    }

    @Test
    void settlement_without_merchant_is_rejected_not_falling_back_to_tenant() {
        assertThatThrownBy(() -> settleService.calculate(new SettleService.CalculateCommand(
                "T0001", "202612", "T1", 10000, 60, 1000, 3000, 200, null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("商户");
    }

    @Test
    @SuppressWarnings("unchecked")
    void settlement_generation_freezes_net_in_merchant_account() {
        com.pay.milipay.contracts.settle.AccountFreezeApi freeze =
                mock(com.pay.milipay.contracts.settle.AccountFreezeApi.class);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(freeze);
        SettleService svc = new SettleServiceImpl(settleMapper, ledger, riskProvider(false),
                reconProviderReady(), provider, template);

        SettleOrderPO po = svc.calculate(new SettleService.CalculateCommand(
                "T0001", "202612", "T1", 10000, 60, 1000, 3000, 200, "M0001"));

        verify(freeze).freeze(org.mockito.ArgumentMatchers.eq("T0001"),
                org.mockito.ArgumentMatchers.eq("M0001"), org.mockito.ArgumentMatchers.eq(5740L),
                org.mockito.ArgumentMatchers.eq(po.settleNo));
    }

    @Test
    void payout_create_without_merchant_or_account_is_rejected() {
        when(settleMapper.selectOne(any())).thenReturn(confirmedSettle());

        assertThatThrownBy(() -> payoutService.create("T0001", "SO1", 100, "ACC1", "U1",
                null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("绑定");
    }

    @Test
    void payout_review_fails_closed_when_account_check_provider_missing() {
        when(settleMapper.selectOne(any())).thenReturn(confirmedSettle());
        when(payoutMapper.selectOne(any())).thenReturn(payout());
        PayoutService bare = new PayoutServiceImpl(payoutMapper, settleService, riskProvider(false));

        assertThatThrownBy(() -> bare.review("T0001", "PO1", "U2", "U3",
                "FINANCE", "RISK"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("服务不可用");
    }

    @Test
    void payout_null_role_group_is_rejected_not_bypassed() {
        when(settleMapper.selectOne(any())).thenReturn(confirmedSettle());
        when(payoutMapper.selectOne(any())).thenReturn(payout());

        assertThatThrownBy(() -> payoutService.review("T0001", "PO1", "U2", "U3",
                null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("角色组");
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.recon.ReconApi>
            reconProviderReady() {
        com.pay.milipay.contracts.recon.ReconApi recon =
                mock(com.pay.milipay.contracts.recon.ReconApi.class);
        when(recon.settlementReadiness(any(), any(), any()))
                .thenReturn(new com.pay.milipay.contracts.recon.ReconApi.SettlementReadiness(0, 0, true));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.recon.ReconApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(recon);
        return provider;
    }

    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi>
            riskProvider(boolean held) {
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        com.pay.milipay.contracts.risk.RiskApi risk = mock(com.pay.milipay.contracts.risk.RiskApi.class);
        when(risk.underLegalHold(any(com.pay.milipay.contracts.risk.RiskApi.HoldScope.class)))
                .thenReturn(held);
        when(provider.getIfAvailable()).thenReturn(risk);
        return provider;
    }

    @Test
    void negative_settlement_is_rejected() {
        assertThatThrownBy(() -> settleService.calculate(new SettleService.CalculateCommand(
                "T0001", "202612", "T1", 100, 100, 100, 0, 0, "M0001")))
                .isInstanceOf(BizException.class);
    }

    private SettleOrderPO confirmedSettle() {
        SettleOrderPO po = new SettleOrderPO();
        po.settleNo = "SO1";
        po.tenantId = "T0001";
        po.net = 1000L;
        po.status = "CONFIRMED";
        return po;
    }

    @Test
    void payout_requires_two_distinct_reviewers_not_creator() {
        when(settleMapper.selectOne(any())).thenReturn(confirmedSettle());
        when(payoutMapper.selectOne(any())).thenReturn(payout());

        assertThatThrownBy(() -> payoutService.review("T0001", "PO1", "U2", "U2", "FINANCE", "RISK"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> payoutService.review("T0001", "PO1", "U1", "U2", "FINANCE", "RISK"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void payout_two_reviewers_moves_to_reviewed() {
        when(settleMapper.selectOne(any())).thenReturn(confirmedSettle());
        when(payoutMapper.selectOne(any())).thenReturn(payout());

        PayoutOrderPO po = payoutService.review("T0001", "PO1", "U2", "U3",
                "FINANCE", "RISK");

        assertThat(po.status).isEqualTo("REVIEWED");
    }

    @Test
    void payout_same_role_group_is_rejected() {
        when(settleMapper.selectOne(any())).thenReturn(confirmedSettle());
        when(payoutMapper.selectOne(any())).thenReturn(payout());

        assertThatThrownBy(() -> payoutService.review("T0001", "PO1", "U2", "U3",
                "FINANCE", "FINANCE"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("角色组");
    }

    @Test
    void payout_prior_amount_over_net_is_rejected() {
        when(settleMapper.selectOne(any())).thenReturn(confirmedSettle());
        when(payoutMapper.selectOne(any())).thenReturn(payout());
        PayoutOrderPO prior = payout();
        prior.payoutNo = "PO0";
        prior.amount = 900L;
        prior.status = "SUBMITTED";
        when(payoutMapper.selectList(any())).thenReturn(List.of(prior));

        assertThatThrownBy(() -> payoutService.review("T0001", "PO1", "U2", "U3",
                "FINANCE", "RISK"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("前置划付");
    }

    private PayoutOrderPO payout() {
        PayoutOrderPO po = new PayoutOrderPO();
        po.payoutNo = "PO1";
        po.tenantId = "T0001";
        po.settleNo = "SO1";
        po.amount = 500L;
        po.payeeAccountNo = "ACC1";
        po.createdBy = "U1";
        po.status = "DRAFT";
        return po;
    }
}
