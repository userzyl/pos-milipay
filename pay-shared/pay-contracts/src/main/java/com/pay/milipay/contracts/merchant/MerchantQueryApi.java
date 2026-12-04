package com.pay.milipay.contracts.merchant;

/**
 * 商户/服务商只读契约。交易、风控、治理不得直连商户库。
 */
public interface MerchantQueryApi {
    String CONTRACT_VERSION = "v1";
}
