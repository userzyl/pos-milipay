package com.pay.milipay.govern.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 代操作规则（§15.2）。
 *
 * <p>四条红线：原因必填、指定被代理租户、单次最长 24 小时、资金划付与调账禁止代操作。
 * 脱敏快照在落库前完成：手机号/证件/卡号/密钥/密码一律替换为 {@code ***}。</p>
 */
public final class ActAsPolicy {

    /** 单次最长 24 小时（§15.2）。 */
    public static final int MAX_HOURS = 24;

    /** 禁止代操作的资金动作（申请与审批两道都拦）。 */
    private static final List<String> FORBIDDEN_SCOPES = List.of(
            "FINANCE_TRANSFER", "FINANCE_PAYOUT", "FINANCE_ADJUST", "ADJUST",
            "PAYOUT", "TRANSFER", "WITHDRAW");

    private static final Pattern SENSITIVE = Pattern.compile(
            "(\"(?:mobile|phone|idcard|id_card|card_no|bank_account|secret|key|password|token)\"\\s*:\\s*\")[^\"]*\"",
            Pattern.CASE_INSENSITIVE);

    private ActAsPolicy() {
    }

    /** 申请必填与时限校验。 */
    public static void assertRequest(String reason, String targetTenantId,
                                     LocalDateTime startAt, LocalDateTime expireAt) {
        if (reason == null || reason.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "代操作原因必填（§15.2）");
        }
        if (targetTenantId == null || targetTenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "必须指定被代理租户（§15.2）");
        }
        if (startAt == null || expireAt == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "生效时间与失效时间必填");
        }
        if (!expireAt.isAfter(startAt)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "失效时间必须晚于生效时间");
        }
        if (Duration.between(startAt, expireAt).toHours() > MAX_HOURS) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "单次代操作最长 " + MAX_HOURS + " 小时（§15.2）");
        }
    }

    /** 资金划付与调账禁止代操作。 */
    public static void assertScopeAllowed(String scopeJson) {
        String upper = scopeJson == null ? "" : scopeJson.toUpperCase();
        for (String forbidden : FORBIDDEN_SCOPES) {
            if (upper.contains(forbidden)) {
                throw new BizException(CommonErrorCode.NO_PERMISSION,
                        "资金划付与调账禁止代操作：" + forbidden + "（§15.2）");
            }
        }
    }

    /** 双人复核：审批人必须是不同自然人，且都不得是申请人。 */
    public static void assertApprover(String applicant, String approver) {
        if (approver == null || approver.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "审批人必填");
        }
        if (applicant != null && applicant.equalsIgnoreCase(approver)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "代操作审批人不得为申请人本人（§15.2）");
        }
    }

    /** 已过期或未生效均不可进入。 */
    public static void assertActive(LocalDateTime startAt, LocalDateTime expireAt,
                                    LocalDateTime now) {
        if (expireAt == null || !expireAt.isAfter(now)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "代操作已过期，单次最长 " + MAX_HOURS + " 小时（§15.2）");
        }
        if (startAt != null && startAt.isAfter(now)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "代操作尚未生效");
        }
    }

    /** 脱敏请求快照：敏感字段值替换为 ***，保留结构便于审计。 */
    public static String maskSnapshot(String json) {
        if (json == null || json.isBlank()) {
            return "{}";
        }
        return SENSITIVE.matcher(json).replaceAll("$1***\"");
    }
}
