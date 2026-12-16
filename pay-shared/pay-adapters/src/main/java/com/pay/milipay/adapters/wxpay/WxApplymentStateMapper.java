package com.pay.milipay.adapters.wxpay;

import java.util.Map;
import java.util.Set;

/**
 * P-D3 / W18：微信 {@code applyment_state} 八值 → 平台九态。
 *
 * <p>未知状态一律保留原码并标记 unknown，调用方不得推断为"已开通"。</p>
 */
public final class WxApplymentStateMapper {

    public static final String UNSUBMITTED = "UNSUBMITTED";
    public static final String AUDITING = "AUDITING";
    public static final String REJECTED = "REJECTED";
    public static final String ACCOUNT_NEED_VERIFY = "ACCOUNT_NEED_VERIFY";
    public static final String NEED_SIGN = "NEED_SIGN";
    public static final String ACTIVE = "ACTIVE";
    public static final String CANCELED = "CANCELED";
    public static final String CHECKING = "CHECKING";
    public static final String FROZEN = "FROZEN";

    /**
     * 两代官方枚举并存：v2（{@code APPLYMENT_STATE_*}）与 v3 服务商进件
     * （{@code CHECKING / ACCOUNT_NEED_VERIFY / AUDITING / REJECTED / NEED_SIGN / FINISH / FROZEN / CANCELED}）。
     * 只映射已知值；未知值原样透传并标记 unknown，调用方不得推断为"已开通"（§4.13.2）。
     */
    private static final Map<String, String> STATE = Map.ofEntries(
            // v2 口径（历史回执兼容）
            Map.entry("APPLYMENT_STATE_EDITTING", UNSUBMITTED),
            Map.entry("APPLYMENT_STATE_AUDITING", AUDITING),
            Map.entry("APPLYMENT_STATE_REJECTED", REJECTED),
            Map.entry("APPLYMENT_STATE_TO_BE_CONFIRMED", ACCOUNT_NEED_VERIFY),
            Map.entry("APPLYMENT_STATE_TO_BE_SIGNED", NEED_SIGN),
            Map.entry("APPLYMENT_STATE_SIGNING", NEED_SIGN),
            Map.entry("APPLYMENT_STATE_FINISHED", ACTIVE),
            Map.entry("APPLYMENT_STATE_CANCELED", CANCELED),
            // v3 服务商进件口径（§4.13.2 八值）
            Map.entry("CHECKING", CHECKING),
            Map.entry("ACCOUNT_NEED_VERIFY", ACCOUNT_NEED_VERIFY),
            Map.entry("AUDITING", AUDITING),
            Map.entry("REJECTED", REJECTED),
            Map.entry("NEED_SIGN", NEED_SIGN),
            Map.entry("FINISH", ACTIVE),
            Map.entry("FROZEN", FROZEN),
            Map.entry("CANCELED", CANCELED));

    /** 明确"未完成、不可下单"的状态集合。 */
    private static final Set<String> NOT_OPEN = Set.of(UNSUBMITTED, AUDITING, REJECTED,
            ACCOUNT_NEED_VERIFY, NEED_SIGN, CANCELED, CHECKING, FROZEN);

    private WxApplymentStateMapper() {
    }

    /** 映射为平台 report_status；未知原码透传。 */
    public static String toReportStatus(String wxState) {
        if (wxState == null || wxState.isBlank()) {
            return UNSUBMITTED;
        }
        return STATE.getOrDefault(wxState.trim(), wxState.trim());
    }

    /** 是否未知状态码（需要停留态 + 告警，不得落开通）。 */
    public static boolean unknown(String wxState) {
        return wxState != null && !wxState.isBlank() && !STATE.containsKey(wxState.trim());
    }

    /** 只有 v2 FINISHED / v3 FINISH 且拿到 sub_mchid 才算开通（W18 / §4.13.2）。 */
    public static boolean finished(String wxState, String subMchid) {
        return ("APPLYMENT_STATE_FINISHED".equalsIgnoreCase(wxState)
                || "FINISH".equalsIgnoreCase(wxState))
                && subMchid != null && !subMchid.isBlank();
    }

    /** 只有 ACTIVE 视为已开通；其余（含未知原码）一律不可下单。 */
    public static boolean notOpen(String reportStatus) {
        return reportStatus == null || !ACTIVE.equals(reportStatus);
    }
}
