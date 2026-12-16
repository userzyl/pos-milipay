package com.pay.milipay.settle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountFlowRepository;
import com.pay.milipay.settle.repository.AccountRepository;
import com.pay.milipay.settle.repository.VoucherRepository;
import com.pay.milipay.settle.repository.model.VoucherPO;
import com.pay.milipay.settle.service.impl.AccountFreezeServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/** 退款前置：PAY_IN 凭证存在才算已入账。 */
class AccountFreezePaymentPostedTest {

    private VoucherRepository voucherMapper;
    private AccountFreezeServiceImpl service;

    @BeforeEach
    void setUp() {
        voucherMapper = mock(VoucherRepository.class);
        service = new AccountFreezeServiceImpl(mock(AccountRepository.class),
                mock(AccountBalanceRepository.class), mock(AccountFlowRepository.class),
                voucherMapper, mock(TransactionTemplate.class));
    }

    @Test
    void posted_when_pay_in_voucher_exists() {
        VoucherPO voucher = new VoucherPO();
        voucher.voucherNo = "VC1";
        when(voucherMapper.selectOne(any())).thenReturn(voucher);

        assertThat(service.paymentPosted("T1", "P1")).contains(true);
    }

    @Test
    void not_posted_when_voucher_missing() {
        when(voucherMapper.selectOne(any())).thenReturn(null);

        assertThat(service.paymentPosted("T1", "P1")).contains(false);
    }

    @Test
    void blank_arguments_are_treated_as_not_posted() {
        assertThat(service.paymentPosted(" ", "P1")).contains(false);
        assertThat(service.paymentPosted("T1", "")).contains(false);
    }
}
