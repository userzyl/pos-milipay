package com.pay.milipay.settle.service;

import com.pay.milipay.settle.repository.AccountBalanceRepository;
import com.pay.milipay.settle.repository.AccountRepository;
import com.pay.milipay.settle.repository.model.AccountBalancePO;
import com.pay.milipay.settle.repository.model.AccountPO;
import com.pay.milipay.settle.service.impl.AccountOpenApiImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionTemplate;

class AccountOpenApiImplTest {

    private final AccountRepository accountMapper = mock(AccountRepository.class);
    private final AccountBalanceRepository balanceMapper = mock(AccountBalanceRepository.class);
    private final TransactionTemplate template = mock(TransactionTemplate.class);

    private AccountOpenApiImpl api() {
        org.mockito.Mockito.doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> c =
                    inv.getArgument(0);
            c.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        return new AccountOpenApiImpl(accountMapper, balanceMapper, template);
    }

    @Test
    void existing_account_is_returned_idempotently() {
        AccountPO existing = new AccountPO();
        existing.accountNo = "AC_EXIST";
        when(accountMapper.selectOne(any())).thenReturn(existing);

        assertThat(api().open("T1", "M1", "MCH")).isEqualTo("AC_EXIST");
        verify(accountMapper, never()).insert(any(AccountPO.class));
        verify(balanceMapper, never()).insert(any(AccountBalancePO.class));
    }

    @Test
    void new_account_creates_zero_balance() {
        when(accountMapper.selectOne(any())).thenReturn(null);

        String accountNo = api().open("T1", "M1", "MCH");

        assertThat(accountNo).startsWith("AC");
        ArgumentCaptor<AccountPO> account = ArgumentCaptor.forClass(AccountPO.class);
        verify(accountMapper).insert(account.capture());
        assertThat(account.getValue().tenantId).isEqualTo("T1");
        assertThat(account.getValue().accountType).isEqualTo("MCH");
        assertThat(account.getValue().ownerNo).isEqualTo("M1");
        ArgumentCaptor<AccountBalancePO> balance = ArgumentCaptor.forClass(AccountBalancePO.class);
        verify(balanceMapper).insert(balance.capture());
        assertThat(balance.getValue().available).isZero();
        assertThat(balance.getValue().frozen).isZero();
        assertThat(balance.getValue().inTransit).isZero();
    }
}
