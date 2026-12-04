package com.pay.milipay.settle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.entity.AccountBalancePO;
import com.pay.milipay.settle.entity.PayoutOrderPO;
import com.pay.milipay.settle.entity.SettleOrderPO;
import com.pay.milipay.settle.mapper.AccountBalanceMapper;
import com.pay.milipay.settle.mapper.AccountFlowMapper;
import com.pay.milipay.settle.mapper.EntryMapper;
import com.pay.milipay.settle.mapper.PayoutOrderMapper;
import com.pay.milipay.settle.mapper.SettleOrderMapper;
import com.pay.milipay.settle.mapper.VoucherMapper;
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

    @Mock private AccountBalanceMapper balanceMapper;
    @Mock private AccountFlowMapper flowMapper;
    @Mock private VoucherMapper voucherMapper;
    @Mock private EntryMapper entryMapper;
    @Mock private SettleOrderMapper settleMapper;
    @Mock private PayoutOrderMapper payoutMapper;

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
        ledger = new LedgerService(balanceMapper, flowMapper, voucherMapper, entryMapper, template);
        settleService = new SettleService(settleMapper);
        payoutService = new PayoutService(payoutMapper, settleService);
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
        verify(flowMapper, org.mockito.Mockito.never()).insert(any(com.pay.milipay.settle.entity.AccountFlowPO.class));
    }

    @Test
    void balanced_post_writes_flow_and_entry_and_updates_balance() {
        when(balanceMapper.selectOne(any())).thenReturn(balance(1000));

        LedgerService.PostResult result = ledger.post(post(100));

        assertThat(result.totalFen()).isEqualTo(100);
        verify(flowMapper, org.mockito.Mockito.times(2)).insert(any(com.pay.milipay.settle.entity.AccountFlowPO.class));
        verify(entryMapper, org.mockito.Mockito.times(2)).insert(any(com.pay.milipay.settle.entity.EntryPO.class));
        verify(voucherMapper).insert(any(com.pay.milipay.settle.entity.VoucherPO.class));
        verify(balanceMapper, org.mockito.Mockito.times(2)).updateById(any(AccountBalancePO.class));
    }

    @Test
    void settle_formula_deducts_all_six_items() {
        SettleOrderPO po = settleService.calculate(new SettleService.CalculateCommand(
                "T0001", "202612", "T1", 10000, 60, 1000, 50, 200, 300));

        assertThat(po.net).isEqualTo(8390);
        verify(settleMapper).insert(any(SettleOrderPO.class));
    }

    @Test
    void negative_settlement_is_rejected() {
        assertThatThrownBy(() -> settleService.calculate(new SettleService.CalculateCommand(
                "T0001", "202612", "T1", 100, 100, 100, 0, 0, 0)))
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

        assertThatThrownBy(() -> payoutService.review("T0001", "PO1", "U2", "U2", "U1"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> payoutService.review("T0001", "PO1", "U1", "U2", "U1"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void payout_two_reviewers_moves_to_reviewed() {
        when(settleMapper.selectOne(any())).thenReturn(confirmedSettle());
        when(payoutMapper.selectOne(any())).thenReturn(payout());

        PayoutOrderPO po = payoutService.review("T0001", "PO1", "U2", "U3", "U1");

        assertThat(po.status).isEqualTo("REVIEWED");
    }

    private PayoutOrderPO payout() {
        PayoutOrderPO po = new PayoutOrderPO();
        po.payoutNo = "PO1";
        po.tenantId = "T0001";
        po.settleNo = "SO1";
        po.amount = 500L;
        po.status = "DRAFT";
        return po;
    }
}
