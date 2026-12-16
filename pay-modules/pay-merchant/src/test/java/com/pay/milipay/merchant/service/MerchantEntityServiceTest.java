package com.pay.milipay.merchant.service;

import com.pay.milipay.merchant.*;
import com.pay.milipay.merchant.service.*;
import com.pay.milipay.merchant.repository.*;
import com.pay.milipay.merchant.repository.model.*;

import com.pay.milipay.merchant.service.impl.MerchantEntityServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.merchant.service.MerchantEntityService;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MerchantEntityServiceTest {

    @Test
    void all_22_tables_are_registered() {
        MerchantEntityService service = new MerchantEntityServiceImpl(new ObjectMapper(),
                null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null);
        assertThat(service.supportedTypes()).hasSize(22);
        assertThat(service.supportedTypes()).contains("store", "terminal", "app_secret", "mch_change");
        assertThat(service.supportedTypes()).doesNotContain("mch_profile", "applyment");
    }

    @SuppressWarnings("unchecked")
    @Test
    void settlement_account_cipher_and_hash_are_masked_in_list() {
        SettlementAccountRepository repo = mock(SettlementAccountRepository.class);
        SettlementAccountPO po = new SettlementAccountPO();
        po.tenantId = "T1";
        po.accountNameCipher = "cipher-name";
        po.accountNoCipher = "cipher-no";
        po.accountNoHash = "account-hash";
        po.accountNoMask = "****1234";
        when(repo.selectList(any())).thenReturn(List.of(po));

        MerchantEntityService service = new MerchantEntityServiceImpl(new ObjectMapper(),
                null, null, null, repo, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null);

        SettlementAccountPO row = (SettlementAccountPO) service.list("settlement_account", "T1").get(0);

        assertThat(row.accountNameCipher).isNull();
        assertThat(row.accountNoCipher).isNull();
        assertThat(row.accountNoHash).isNull();
        assertThat(row.accountNoMask).isEqualTo("****1234");
    }
}
