package com.pay.milipay.identity.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * §3.11.2（第 586–599 行）账号生命周期动作规则。
 *
 * <p>八类动作：新建、编辑、停用、启用、锁定/解锁、重置密码、强制改密、离职交接。</p>
 *
 * <p>六条最容易漏的硬约束集中在这里，避免散落在 Controller/Service：
 * <ol>
 *   <li>创建人 ≠ 被创建人（平台岗，第 590 行）</li>
 *   <li>无角色不得建号（第 590 行）</li>
 *   <li>停用必须 token_version +1（第 592、599 行）</li>
 *   <li>交接完成才允许停用（第 597 行）</li>
 *   <li>连续停用超 90 天需管理员复核（第 593 行）</li>
 *   <li>启用需重新绑定手机号验证（第 593 行）</li>
 * </ol></p>
 */
public final class AccountLifecycle {

    /** 连续停用超过该天数需管理员复核（第 593 行）。 */
    public static final int LONG_DISABLED_DAYS = 90;

    /** 账号状态。 */
    public enum Status {
        /** 正常。 */
        ACTIVE,
        /** 停用。 */
        DISABLED,
        /** 锁定（失败次数/风控/人工）。 */
        LOCKED
    }

    /**
     * 新建账号的必填与约束（第 590 行）。
     *
     * @param creatorUserNo 创建人账号
     * @param loginName     登录名
     * @param ownerType     所属主体类型 PLATFORM/SP/MCH/DIRECT
     * @param roleCodes     角色
     */
    public static void assertCreateAllowed(String creatorUserNo, String loginName,
                                          String ownerType, List<String> roleCodes) {
        requireText(loginName, "登录名");
        requireText(ownerType, "所属主体");
        if (roleCodes == null || roleCodes.stream().filter(r -> r != null && !r.isBlank()).count() == 0) {
            // 第 590 行禁止"无角色建号"
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "必须指定角色，禁止无角色建号（§3.11.2）");
        }
        // 第 590 行：创建人与被创建人不得为同一人（只约束平台岗）
        if ("PLATFORM".equals(ownerType) && creatorUserNo != null
                && creatorUserNo.equalsIgnoreCase(loginName)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "平台岗创建人与被创建人不得为同一人（§3.11.2）");
        }
    }

    /**
     * 创建人 ≠ 被创建人（平台岗）：以<b>账号对象</b>比较，而不是拿 creatorUserNo 去比登录名。
     *
     * <p>原实现直接比较 {@code creatorUserNo.equalsIgnoreCase(loginName)}：账号标识与登录名
     * 是两套命名空间（种子数据 U0001 vs admin），几乎永不相等，等于这条约束没生效。
     * 正确做法是先按 creatorUserNo 查出创建人的登录名，再与新账号登录名比较。</p>
     *
     * @param creatorLoginName 创建人账号的登录名（由服务层查库得到）
     * @param newLoginName     待创建账号登录名
     * @param ownerType        所属主体；只约束平台岗
     */
    public static void assertCreatorNotSelf(String creatorLoginName, String newLoginName,
                                            String ownerType) {
        if ("PLATFORM".equals(ownerType) && creatorLoginName != null
                && creatorLoginName.equalsIgnoreCase(newLoginName)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "平台岗创建人与被创建人不得为同一人（§3.11.2）");
        }
    }

    /**
     * 编辑动作：允许改的字段是有限集合，登录名与所属主体永不可改（第 591 行）。
     *
     * @throws BizException 试图改登录名或所属主体
     */
    public static void assertEditable(String loginName, String newLoginName,
                                      String ownerType, String newOwnerType) {
        if (newLoginName != null && !newLoginName.equals(loginName)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "登录名不可编辑（§3.11.2）");
        }
        if (newOwnerType != null && !newOwnerType.equals(ownerType)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "所属主体不可编辑；换主体等于换账号（§3.11.2）");
        }
    }

    /**
     * 手机号变更需短信验证新号（第 591 行）。
     *
     * @param newMobileMatches 新号码是否通过短信验证
     */
    public static void assertMobileChangeVerified(boolean newMobileMatches) {
        if (!newMobileMatches) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "手机号变更需先短信验证新号（§3.11.2）");
        }
    }

    /** 停用必须填原因（第 592 行"必填：原因、生效时点"）。 */
    public static void assertDisableReason(String reason) {
        requireText(reason, "停用原因");
    }

    /**
     * 停用必须把 token_version +1（第 592、599 行）。
     *
     * <p>这是账号域最容易漏的一条：只改 status 不升版本，已签发令牌在有效期内仍可用，
     * 停用等于没停。返回值直接用于写库，避免调用方忘记 +1。</p>
     */
    public static int nextTokenVersionOnDisable(int currentVersion) {
        return currentVersion + 1;
    }

    /**
     * 停用前必须完成交接（第 597 行、验收要点 6）。
     *
     * @param handoverTo              已登记接手人；为空表示未交接
     * @param pendingApprovalCount    该账号名下审批中/执行中的单据数
     * @throws BizException 未指定接手人，或仍有无主单据
     */
    public static void assertHandoverDoneBeforeDisable(String handoverTo, long pendingApprovalCount) {
        if (handoverTo == null || handoverTo.isBlank()) {
            // 第 652 行验收要点 6：未指定接手人时"停用"被拒绝并列出待交接的审批中单据
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "离职交接未指定接手人，停用被拒绝；待交接审批中单据 " + pendingApprovalCount + " 件（§3.11.2）");
        }
        if (pendingApprovalCount > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "仍有 " + pendingApprovalCount + " 件审批中单据未转派或撤回，不得停用（§3.11.2）");
        }
    }

    /**
     * 启用前需重新绑定手机号验证（第 593 行）。
     *
     * @throws BizException 未验证
     */
    public static void assertEnableVerified(boolean mobileVerified) {
        if (!mobileVerified) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "启用账号需重新绑定手机号验证（§3.11.2）");
        }
    }

    /**
     * 连续停用超过 90 天需管理员复核（第 593 行）。
     *
     * @return 是否需复核
     */
    public static boolean needsReviewBeforeEnable(LocalDateTime disabledAt, LocalDateTime now) {
        if (disabledAt == null || now == null) {
            return false;
        }
        return disabledAt.plusDays(LONG_DISABLED_DAYS).isBefore(now);
    }

    /**
     * 启用后确认需复核时必须提供复核人（第 593 行）。
     *
     * @throws BizException 需要复核但未提供复核人
     */
    public static void assertReviewProvided(LocalDateTime disabledAt, LocalDateTime now,
                                            String reviewer) {
        if (needsReviewBeforeEnable(disabledAt, now) && (reviewer == null || reviewer.isBlank())) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "连续停用超过 " + LONG_DISABLED_DAYS + " 天，启用需管理员复核并登记复核人（§3.11.2）");
        }
    }

    /**
     * 启用不等于"恢复全部旧权限"（第 593 行禁止项）：原角色可能已被回收，
     * 启用只能回到"当前应有的权限"，那由角色分配决定，不由启用动作恢复。
     *
     * <p>本方法只做断言，防止调用方顺手把旧角色写回去。</p>
     */
    public static void assertNoPermissionRestore(boolean restoringOldRoles) {
        if (restoringOldRoles) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "启用不得一键恢复全部旧权限（§3.11.2 禁止项）");
        }
    }

    /** 人工锁定只能人工解锁并留痕（第 594 行）。 */
    public static void assertManualUnlockOperator(String operator) {
        requireText(operator, "解锁操作人");
    }

    /** 人工锁定不设自动解锁时刻；失败锁定才有（第 594 行）。 */
    public static LocalDateTime autoUnlockAtFor(LoginLockPolicy.LockReason reason,
                                                LocalDateTime now) {
        if (reason == LoginLockPolicy.LockReason.FAIL_COUNT) {
            return now.plusMinutes(LoginLockPolicy.AUTO_LOCK_MINUTES);
        }
        return null;
    }

    /**
     * 重置密码不得返回明文，且必须强制改密 + 踢下线（第 595 行）。
     *
     * @throws BizException 试图返回明文
     */
    public static void assertNoPlaintextPassword(String plaintextInResponse) {
        if (plaintextInResponse != null && !plaintextInResponse.isBlank()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "重置密码不得返回明文（§3.11.2 禁止项）");
        }
    }

    private static void requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, label + " 必填");
        }
    }
}
