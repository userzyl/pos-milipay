package com.pay.milipay.merchant.domain.policy;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 进件入口三步判定（02/26 §applyment）：渠道直连标记、既有服务商绑定、合同类型。
 * 三者不一致直接拒绝，不取多数、不默认间连；结果只能由系统写入。
 */
public final class EntryModeResolver {

    public record Decision(boolean ok, String entryMode, String conflictReason, Map<String, Object> evidence) {
    }

    private EntryModeResolver() {
    }

    public static Decision resolve(boolean channelDirect, String boundSpNo, String contractType) {
        String channelMode = channelDirect ? "DIRECT" : "INDIRECT";
        String bindingMode = boundSpNo != null && !boundSpNo.isBlank() && !"0".equals(boundSpNo)
                ? "INDIRECT" : null;
        String contractMode = "DIRECT".equalsIgnoreCase(contractType) ? "DIRECT"
                : "INDIRECT".equalsIgnoreCase(contractType) ? "INDIRECT" : null;

        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("channelDirect", channelDirect);
        evidence.put("channelMode", channelMode);
        evidence.put("boundSpNo", boundSpNo);
        evidence.put("bindingMode", bindingMode);
        evidence.put("contractType", contractType);

        if (contractMode == null) {
            return new Decision(false, null, "contractType missing/invalid", evidence);
        }
        if (!channelMode.equals(contractMode)) {
            evidence.put("conflict", "CHANNEL_VS_CONTRACT");
            return new Decision(false, null, "渠道直连标记与合同类型冲突", evidence);
        }
        if (bindingMode != null && !bindingMode.equals(contractMode)) {
            evidence.put("conflict", "BINDING_VS_CONTRACT");
            return new Decision(false, null, "既有服务商绑定与合同类型冲突", evidence);
        }
        evidence.put("decidedAt", java.time.Instant.now().toString());
        return new Decision(true, contractMode, null, evidence);
    }
}
