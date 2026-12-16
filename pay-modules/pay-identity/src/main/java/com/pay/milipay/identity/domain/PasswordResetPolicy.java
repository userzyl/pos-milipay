package com.pay.milipay.identity.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.time.LocalDateTime;

/**
 * 找回密码规则（§3.11.5 第 634 行）。
 *
 * <p>原文：短信验证码 + 身份复核（平台岗需第二管理员审批）；重置链接 15 分钟有效、一次性。</p>
 *
 * <p>三条硬约束放在领域层，避免控制器各写一遍：
 * <ol>
 *   <li>令牌 15 分钟过期；</li>
 *   <li>令牌一次性（用过即失效，重复使用按无效处理）；</li>
 *   <li>平台岗必须由第二管理员审批，且审批人 ≠ 申请人。</li>
 * </ol></p>
 */
public final class PasswordResetPolicy {

    /** 重置令牌有效期（分钟）。 */
    public static final int TOKEN_TTL_MINUTES = 15;

    private PasswordResetPolicy() {
    }

    /**
     * 平台岗找回密码必须提供第二管理员审批人。
     *
     * @param platformAccount 是否平台岗
     * @param applicant       申请人
     * @param approver        审批人
     * @throws BizException 平台岗缺少审批人或审批人等于申请人
     */
    public static void assertApproval(boolean platformAccount, String applicant, String approver) {
        if (!platformAccount) {
            return;
        }
        if (approver == null || approver.isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "平台岗找回密码需第二管理员审批（§3.11.5）");
        }
        if (approver.equalsIgnoreCase(applicant)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "平台岗找回密码的审批人不得为申请人本人（§3.11.5）");
        }
    }

    /**
     * 令牌可用性：未使用 + 未过期。
     *
     * @throws BizException 令牌已使用或已过期
     */
    public static void assertTokenUsable(LocalDateTime expireAt, LocalDateTime usedAt,
                                         LocalDateTime now) {
        if (usedAt != null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "重置令牌已使用，一次性令牌不可重复使用（§3.11.5）");
        }
        if (expireAt == null || expireAt.isBefore(now)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "重置令牌已过期，请重新发起找回（有效期 " + TOKEN_TTL_MINUTES + " 分钟，§3.11.5）");
        }
    }

    /** 签发时刻 → 过期时刻。 */
    public static LocalDateTime expiryFrom(LocalDateTime issuedAt) {
        return issuedAt.plusMinutes(TOKEN_TTL_MINUTES);
    }
}
