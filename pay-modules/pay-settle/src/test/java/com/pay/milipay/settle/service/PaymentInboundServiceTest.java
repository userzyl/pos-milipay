package com.pay.milipay.settle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.service.impl.PaymentInboundServiceImpl;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** 支付成功入账：分录口径（借 1101 / 贷 2001+4001）与资金腿净额。 */
class PaymentInboundServiceTest {

    private LedgerService ledgerService;
    private MerchantAccountService merchantAccountService;
    private PaymentInboundService inboundService;

    @BeforeEach
    void setUp() {
        ledgerService = mock(LedgerService.class);
        merchantAccountService = mock(MerchantAccountService.class);
        when(merchantAccountService.ensureOpen("T1", "M1")).thenReturn("A1");
        when(ledgerService.post(any())).thenReturn(new LedgerService.PostResult("VC1", 100));
        inboundService = new PaymentInboundServiceImpl(ledgerService, merchantAccountService);
    }

    @Test
    void pay_in_posts_receivable_against_payable_and_fee() {
        boolean posted = inboundService.postPayIn("T1", "M1", "P1", 100, 2);

        assertThat(posted).isTrue();
        ArgumentCaptor<LedgerService.PostCommand> captor =
                ArgumentCaptor.forClass(LedgerService.PostCommand.class);
        verify(ledgerService).post(captor.capture());
        LedgerService.PostCommand command = captor.getValue();
        assertThat(command.bizType()).isEqualTo(PaymentInboundService.BIZ_TYPE);
        assertThat(command.refNo()).isEqualTo("P1");
        verify(merchantAccountService).ensureOpen("T1", "M1");

        List<LedgerService.Leg> legs = command.legs();
        assertThat(legs).hasSize(3);
        LedgerService.Leg fund = legs.get(0);
        assertThat(fund.glOnly()).isFalse();
        assertThat(fund.accountNo()).isEqualTo("A1");
        assertThat(fund.accountCode()).isEqualTo("2001");
        assertThat(fund.direction()).isEqualTo(LedgerService.Direction.IN);
        assertThat(fund.amount()).isEqualTo(98);
        assertThat(fund.resolvedEntrySide()).isEqualTo(LedgerService.EntrySide.CREDIT);

        assertThat(legs).filteredOn(l -> l.glOnly() && l.accountCode().equals("1101"))
                .singleElement()
                .satisfies(l -> {
                    assertThat(l.direction()).isEqualTo(LedgerService.Direction.IN);
                    assertThat(l.amount()).isEqualTo(100);
                    assertThat(l.resolvedEntrySide()).isEqualTo(LedgerService.EntrySide.DEBIT);
                });
        assertThat(legs).filteredOn(l -> l.glOnly() && l.accountCode().equals("4001"))
                .singleElement()
                .satisfies(l -> {
                    assertThat(l.direction()).isEqualTo(LedgerService.Direction.OUT);
                    assertThat(l.amount()).isEqualTo(2);
                    assertThat(l.resolvedEntrySide()).isEqualTo(LedgerService.EntrySide.CREDIT);
                });
    }

    @Test
    void zero_fee_omits_fee_leg() {
        inboundService.postPayIn("T1", "M1", "P2", 100, 0);

        ArgumentCaptor<LedgerService.PostCommand> captor =
                ArgumentCaptor.forClass(LedgerService.PostCommand.class);
        verify(ledgerService).post(captor.capture());
        assertThat(captor.getValue().legs()).hasSize(2);
        assertThat(captor.getValue().legs()).noneMatch(l -> "4001".equals(l.accountCode()));
    }

    @Test
    void invalid_amount_or_fee_is_rejected_before_ledger() {
        assertThatThrownBy(() -> inboundService.postPayIn("T1", "M1", "P3", 0, 0))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> inboundService.postPayIn("T1", "M1", "P3", 100, 101))
                .isInstanceOf(BizException.class);
        verify(ledgerService, never()).post(any());
    }
}
