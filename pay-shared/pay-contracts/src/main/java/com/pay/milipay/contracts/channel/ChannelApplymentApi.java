package com.pay.milipay.contracts.channel;

import java.util.Map;

/**
 * P-D3：渠道进件契约。平台只传渠道语义字段，不暴露平台商户模型。
 */
public interface ChannelApplymentApi {

    record ChannelApplymentCommand(String tenantId, String sourceNo, String channelCode,
                                   String businessCode, Map<String, String> fields,
                                   Map<String, String> sensitiveFields) {
    }

    record ChannelApplymentView(String businessCode, String applymentId, String subMchid,
                                String signUrl, String rawState, String stateMsg,
                                String auditDetailJson, boolean finished) {
    }

    ChannelApplymentView submit(ChannelApplymentCommand command);

    ChannelApplymentView query(String tenantId, String sourceNo, String channelCode,
                               String businessCode, String applymentId);

    String CONTRACT_VERSION = "v1";
}
