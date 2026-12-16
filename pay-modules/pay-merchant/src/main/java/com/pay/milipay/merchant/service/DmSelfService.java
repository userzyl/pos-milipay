package com.pay.milipay.merchant.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 直连商户自助能力（§7.1.2 / §7.1.4，P-DM-06..08）。
 *
 * <p>直连没有服务商、号源与子商户号；本服务只读签约/结算配置并维护合单开关。
 * 合单四前置（协议允许 / 渠道支持 / 风控通过 / 独立结算已配置）缺一即拒绝开启；
 * 停用前必须先关合单。</p>
 */
public interface DmSelfService {

    /** 渠道签约关系行。 */
    record SignRow(String channelCode, String channelName, String ownMerchantNo,
                   String protocolVersion, String signStatus, LocalDateTime signedAt,
                   LocalDateTime expireAt, String appId) {
    }

    record SignsView(String mchNo, List<SignRow> signs) {
    }

    record SettleStoreRow(String storeNo, String storeName, String settleMode, boolean independent,
                          String accountMask) {
    }

    record SettleConfigView(String mchNo, String settleMode, String settleAccountName,
                            String settleAccountMask, String bankName, boolean verified,
                            LocalDateTime verifiedAt, List<SettleStoreRow> stores) {
    }

    record Precondition(String key, String label, boolean passed) {
    }

    record CombineView(boolean enabled, List<Precondition> preconditions) {
    }

    SignsView signs(String tenantId, String mchNo);

    SettleConfigView settleConfig(String tenantId, String mchNo);

    CombineView combineStatus(String tenantId, String mchNo);

    CombineView setCombine(String tenantId, String mchNo, boolean enabled, String operator);
}
