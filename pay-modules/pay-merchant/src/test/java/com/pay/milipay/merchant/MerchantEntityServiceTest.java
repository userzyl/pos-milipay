package com.pay.milipay.merchant;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.merchant.service.MerchantEntityService;
import org.junit.jupiter.api.Test;

class MerchantEntityServiceTest {

    @Test
    void all_22_tables_are_registered() {
        MerchantEntityService service = new MerchantEntityService(new ObjectMapper(),
                null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null);
        assertThat(service.supportedTypes()).hasSize(22);
        assertThat(service.supportedTypes()).contains("store", "terminal", "app_secret", "mch_change");
        assertThat(service.supportedTypes()).doesNotContain("mch_profile", "applyment");
    }
}
