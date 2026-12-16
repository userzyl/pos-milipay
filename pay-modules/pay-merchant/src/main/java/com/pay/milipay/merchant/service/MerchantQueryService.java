package com.pay.milipay.merchant.service;

import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import java.util.Optional;

public interface MerchantQueryService extends MerchantQueryApi {

    public Optional<MerchantSnapshot> find(String tenantId, String mchNo);
    public java.util.Optional<LimitSnapshot> limits(String tenantId, String mchNo);

    /**
     * 掩码口径（F09 P2，与 {@link MerchantQueryApi#payoutAccountValid} 一致）：
     * {@code accountNo} 必须传 {@code account_no_mask}（形如 "****1234"），传全号一律判无效。
     */
    public boolean payoutAccountValid(String tenantId, String accountNo);
}
