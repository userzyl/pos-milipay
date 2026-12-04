package com.pay.milipay.contracts.merchant;

import java.util.Optional;

/**
 * 商户/服务商只读契约。交易、风控、治理不得直连商户库；
 * 商户绑定号源只允许经 ChannelQueryApi 读取渠道能力。
 */
public interface MerchantQueryApi {

    String CONTRACT_VERSION = "v2";

    record MerchantSnapshot(String mchNo, String tenantId, String spNo, String status,
                            String entryMode, String categoryCode, String riskLevel) {
    }

    Optional<MerchantSnapshot> find(String tenantId, String mchNo);
}
