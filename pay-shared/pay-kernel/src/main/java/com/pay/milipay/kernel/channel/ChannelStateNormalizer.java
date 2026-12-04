package com.pay.milipay.kernel.channel;

import java.util.Set;

/**
 * 渠道六态归一。判定顺序（02/15 §5）：
 * <ol>
 *     <li>适配器自身故障 → 系统错误</li>
 *     <li>验签不通过 → 接口层错误</li>
 *     <li>成功码且金额三校验通过 → 成功；成功码但金额不符 → 未知</li>
 *     <li>明确失败码 → 失败</li>
 *     <li>处理中码 → 处理中</li>
 *     <li>超时/网络/5xx/不可解析 → 未知</li>
 *     <li>兜底 → 未知</li>
 * </ol>
 */
public final class ChannelStateNormalizer {

    public record NormalizeInput(boolean adapterFault,
                                 boolean verified,
                                 String rawCode,
                                 Set<String> successCodes,
                                 Set<String> failCodes,
                                 Set<String> processingCodes,
                                 boolean amountMatched,
                                 boolean transportFailure,
                                 boolean http5xx,
                                 boolean parsable) {

        public NormalizeInput {
            successCodes = successCodes == null ? Set.of() : Set.copyOf(successCodes);
            failCodes = failCodes == null ? Set.of() : Set.copyOf(failCodes);
            processingCodes = processingCodes == null ? Set.of() : Set.copyOf(processingCodes);
        }
    }

    private ChannelStateNormalizer() {
    }

    /**
     * 判定顺序不可调：适配器故障/验签 → 不可解析/网络/5xx → 成功码+金额 → 失败码 → 处理中码 → 未知。
     * 成功码但金额不符必须落 UNKNOWN，绝不能判成功；未知/接口错/系统错都保持处理中。
     */
    public static ChannelState normalize(NormalizeInput input) {
        if (input.adapterFault()) {
            return ChannelState.SYSTEM_ERROR;
        }
        if (!input.verified()) {
            return ChannelState.INTERFACE_ERROR;
        }
        if (!input.parsable() || input.transportFailure() || input.http5xx()) {
            return ChannelState.UNKNOWN;
        }
        String code = input.rawCode();
        if (code != null && input.successCodes().contains(code)) {
            return input.amountMatched() ? ChannelState.SUCCESS : ChannelState.UNKNOWN;
        }
        if (code != null && input.failCodes().contains(code)) {
            return ChannelState.FAILED;
        }
        if (code != null && input.processingCodes().contains(code)) {
            return ChannelState.PROCESSING;
        }
        return ChannelState.UNKNOWN;
    }
}
