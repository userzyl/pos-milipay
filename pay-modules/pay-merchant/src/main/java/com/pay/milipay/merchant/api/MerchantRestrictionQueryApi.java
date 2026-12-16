package com.pay.milipay.merchant.api;

/**
 * 兼容别名：契约已迁至 {@code pay-contracts}，供交易域等跨模块只读注入。
 * 保留本接口避免商户域内既有调用改动；新代码请直接使用契约包中的同名接口。
 */
@Deprecated
public interface MerchantRestrictionQueryApi
        extends com.pay.milipay.contracts.merchant.MerchantRestrictionQueryApi {
}
