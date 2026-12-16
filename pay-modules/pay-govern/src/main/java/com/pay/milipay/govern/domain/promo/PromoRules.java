package com.pay.milipay.govern.domain.promo;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * §14.6（第 3201–3203 行）营销四类与红线。
 *
 * <p>红线逐条落地：
 * <ol>
 *   <li><b>券的叠加与互斥规则必须明确</b> —— 不能"默认可以叠加"，
 *       必须显式声明 {@code EXCLUSIVE} 或 {@code STACKABLE} + 叠加组；</li>
 *   <li><b>退款按分摊退券</b> —— 部分退款按金额比例退，不按整张券退；</li>
 *   <li><b>过期不退</b> —— 券过期即失效，不得"过期后补偿"；</li>
 *   <li><b>积分不计入资金、不可兑现金</b> —— 积分只能是计数，不能换钱；</li>
 *   <li><b>储值本金与赠金分离记账，赠金不可提现、不可转赠、需备案</b>；</li>
 *   <li><b>一旦出现"平台内可消费余额"即触碰 G1</b> —— 所以本域<b>不建余额表</b>。</li>
 * </ol></p>
 *
 * <p>G1 是"资金不经平台账户"的红线。储值如果做成平台内可消费余额，
 * 平台就成了资金池，性质从支付 SaaS 变成支付机构。因此本类只做<b>规则校验</b>，
 * 不提供任何"余额入账/消费/提现"能力。</p>
 */
public final class PromoRules {

    /** 活动类型（第 3201 行四类）。 */
    public enum CampaignType {
        /** 优惠券。 */
        COUPON,
        /** 满减折扣。 */
        DISCOUNT,
        /** 会员积分。 */
        POINTS,
        /** 储值规则（只存规则与红线标志，不存余额）。 */
        STORED_RULE
    }

    /** 叠加规则（第 3203 行"必须明确"）。 */
    public enum StackRule {
        /** 互斥。 */
        EXCLUSIVE,
        /** 可叠加。 */
        STACKABLE
    }

    /** 退款策略。 */
    public enum RefundPolicy {
        /** 按分摊退券（第 3203 行默认口径）。 */
        PRORATA,
        /** 不退。 */
        NONE
    }

    private PromoRules() {
    }

    /**
     * 叠加规则必须显式声明（第 3203 行）。
     *
     * @throws BizException 未声明
     */
    public static void assertStackRuleDeclared(StackRule rule, String stackGroup) {
        if (rule == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "券的叠加与互斥规则必须明确声明（§14.6 第 3203 行）");
        }
        if (rule == StackRule.STACKABLE && (stackGroup == null || stackGroup.isBlank())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "声明可叠加时必须指定叠加组，否则无法判定与谁叠加（§14.6）");
        }
    }

    /**
     * 两张券能否同时使用。
     *
     * @return 是否可叠加生效
     */
    public static boolean canStack(StackRule a, String groupA, StackRule b, String groupB) {
        if (a == null || b == null) {
            return false;
        }
        // 任一张是互斥，就不能叠
        if (a == StackRule.EXCLUSIVE || b == StackRule.EXCLUSIVE) {
            return false;
        }
        // 同一叠加组内仍按互斥处理：组是"可与谁叠"的边界
        return groupA != null && groupA.equals(groupB);
    }

    /**
     * 退款按分摊退券（第 3203 行）。
     *
     * @param grantAmountFen 券/优惠总额（分）
     * @param refundFen      本次退款金额（分）
     * @param payAmountFen   原支付金额（分）
     * @return 应退回的优惠金额（分，向下取整，避免多退）
     */
    public static long prorataRefund(long grantAmountFen, long refundFen, long payAmountFen) {
        if (grantAmountFen <= 0 || refundFen <= 0 || payAmountFen <= 0) {
            return 0L;
        }
        if (refundFen >= payAmountFen) {
            // 全额退款：优惠全额退
            return grantAmountFen;
        }
        // 按比例分摊，向下取整：宁少退不多退
        return grantAmountFen * refundFen / payAmountFen;
    }

    /**
     * 过期不退（第 3203 行）。
     *
     * @throws BizException 试图对过期券做补偿
     */
    public static void assertNotCompensateExpired(boolean expired, boolean compensateRequested) {
        if (expired && compensateRequested) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "券过期不退，不得对过期券做补偿（§14.6 第 3203 行）");
        }
    }

    /** 过期判定。 */
    public static boolean expired(LocalDateTime validTo, LocalDateTime now) {
        return validTo != null && now != null && now.isAfter(validTo);
    }

    /**
     * 积分不计入资金、不可兑现金（第 3203 行）。
     *
     * @throws BizException 试图把积分兑换成现金/余额
     */
    public static void assertPointsNotCashable(boolean cashOutRequested) {
        if (cashOutRequested) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "积分不计入资金、不可兑现金（§14.6 第 3203 行）");
        }
    }

    /**
     * 积分发放：整数积分，不做小数。
     *
     * @param paidAmountFen 支付金额（分）
     * @param pointsPerCent 每 1 分给多少积分
     * @return 本次积分
     */
    public static long pointsFor(long paidAmountFen, int pointsPerCent) {
        if (paidAmountFen <= 0 || pointsPerCent <= 0) {
            return 0L;
        }
        return paidAmountFen * pointsPerCent;
    }

    /**
     * 储值红线（第 3203 行）：本金与赠金分离记账；赠金不可提现、不可转赠；需备案。
     *
     * @throws BizException 违反任一红线
     */
    public static void assertStoredValueCompliant(boolean principalSeparated,
                                                  boolean bonusWithdrawable,
                                                  boolean bonusTransferable,
                                                  String filingNo) {
        if (!principalSeparated) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "储值本金与赠金必须分离记账（§14.6 第 3203 行）");
        }
        if (bonusWithdrawable) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "赠金不可提现（§14.6 第 3203 行）");
        }
        if (bonusTransferable) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "赠金不可转赠（§14.6 第 3203 行）");
        }
        if (filingNo == null || filingNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "储值需备案，缺少备案号不得上线（§14.6 第 3203 行）");
        }
    }

    /**
     * G1 红线守卫：一旦出现"平台内可消费余额"，即触碰 G1。
     *
     * <p>本域<b>没有余额概念</b>；任何试图引入余额入账/消费/提现的调用都在这里拒绝。</p>
     *
     * @throws BizException 试图创建平台内可消费余额
     */
    public static void assertNoConsumableBalance(String operation) {
        if (operation == null) {
            return;
        }
        String lower = operation.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("balance") || lower.contains("withdraw") || lower.contains("topup")
                || lower.contains("deposit") || operation.contains("余额")
                || operation.contains("提现") || operation.contains("充值")) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "不得引入平台内可消费余额（触碰 G1）：" + operation);
        }
    }

    /**
     * 活动类型与字段的一致性校验，防止"券里带积分字段"这类脏数据。
     *
     * @throws BizException 字段与类型不匹配
     */
    public static void assertFieldsMatchType(CampaignType type, Long thresholdFen,
                                             Long discountFen, Integer discountRateBp,
                                             Integer pointsPerCent) {
        if (type == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "活动类型必填");
        }
        switch (type) {
            case COUPON -> {
                if (discountFen == null && discountRateBp == null) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "优惠券必须配置 discount_fen 或 discount_rate_bp");
                }
                if (pointsPerCent != null) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "优惠券不应携带积分字段");
                }
            }
            case DISCOUNT -> {
                if (thresholdFen == null || thresholdFen <= 0) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "满减必须配置门槛 threshold_fen");
                }
                if (discountFen == null) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "满减必须配置优惠金额 discount_fen");
                }
            }
            case POINTS -> {
                if (pointsPerCent == null || pointsPerCent <= 0) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "积分活动必须配置 points_per_cent");
                }
                if (discountFen != null) {
                    throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                            "积分不可兑现金，不应携带 discount_fen（§14.6）");
                }
            }
            case STORED_RULE -> {
                if (thresholdFen != null || discountFen != null || discountRateBp != null) {
                    throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                            "储值规则不应携带券/满减字段（只存规则，不存余额）");
                }
            }
        }
    }

    /** 校验活动有效期内。 */
    public static void assertValidWindow(LocalDateTime validFrom, LocalDateTime validTo) {
        if (validFrom == null || validTo == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "活动有效期必填");
        }
        if (!validTo.isAfter(validFrom)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "活动失效时刻必须晚于生效时刻");
        }
    }

    /** 叠加校验：一批券能否同时生效。 */
    public static void assertStackable(List<StackRule> rules, List<String> groups) {
        if (rules == null) {
            return;
        }
        for (int i = 0; i < rules.size(); i++) {
            for (int j = i + 1; j < rules.size(); j++) {
                String groupA = groups == null || groups.size() <= i ? null : groups.get(i);
                String groupB = groups == null || groups.size() <= j ? null : groups.get(j);
                if (!canStack(rules.get(i), groupA, rules.get(j), groupB)) {
                    throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                            "所选优惠不可同时使用（互斥或不在同一叠加组）：第 " + i
                                    + " 与第 " + j + " 项");
                }
            }
        }
    }
}
