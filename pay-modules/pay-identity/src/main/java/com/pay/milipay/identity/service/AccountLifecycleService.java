package com.pay.milipay.identity.service;

import java.time.LocalDateTime;

/**
 * §3.11.2（第 586–599 行）B-13 账号生命周期。
 *
 * <p>八类动作全部在此接口：新建、编辑、停用、启用、锁定/解锁、重置密码、强制改密、离职交接。
 * 每条动作的关键约束在 {@code AccountLifecycle} 里，不在实现类里重复。</p>
 *
 * <p>为什么把 create 放在这里而不是 {@code IdentityAdminService}：后者是"只读治理查询"
 * 的历史入口，加写动作会让只读语义失效；新接口按生命周期组织，权限码可以逐动作区分。</p>
 */
public interface AccountLifecycleService {

    /** 新建账号结果。初始密码只在此返回值里出现一次，不落库、不进日志。 */
    record CreatedAccount(String userNo, String tenantId, String loginName, String initialPassword,
                          boolean mustChangePassword) {
    }

    /** 账号详情。 */
    record AccountView(String userNo, String tenantId, String ownerType, String loginName,
                       String realName, String mobileMask, String status, String lockReason,
                       LocalDateTime lockedUntil, int failCount, boolean pwdMustChange,
                       LocalDateTime passwordChangedAt, LocalDateTime disabledAt, String handoverTo,
                       boolean mfaEnabled) {
    }

    /**
     * 新建命令。
     *
     * <p>手机号入参保留两种口径：前端新契约传明文 {@code mobile}（服务端哈希+掩码），
     * 兼容旧调用方传入 {@code mobileHash/mobileMask}。两者同时存在时以明文为准。</p>
     */
    record CreateCommand(String tenantId, String ownerType, String ownerNo, String loginName,
                         String mobileHash, String mobileMask, java.util.List<String> roleCodes,
                         String creatorUserNo, String realName, String mobile) {

        /** 兼容旧调用（不含姓名与明文手机号）。 */
        public CreateCommand(String tenantId, String ownerType, String ownerNo, String loginName,
                             String mobileHash, String mobileMask, java.util.List<String> roleCodes,
                             String creatorUserNo) {
            this(tenantId, ownerType, ownerNo, loginName, mobileHash, mobileMask, roleCodes,
                    creatorUserNo, null, null);
        }
    }

    record EditCommand(String tenantId, String userNo, String newLoginName, String newOwnerType,
                       String newMobileHash, String newMobileMask, boolean newMobileVerified,
                       String operator, String realName, String mobile) {

        /** 兼容旧调用（不含姓名与明文手机号）。 */
        public EditCommand(String tenantId, String userNo, String newLoginName, String newOwnerType,
                           String newMobileHash, String newMobileMask, boolean newMobileVerified,
                           String operator) {
            this(tenantId, userNo, newLoginName, newOwnerType, newMobileHash, newMobileMask,
                    newMobileVerified, operator, null, null);
        }
    }

    /**
     * 新建账号：初始密码随机生成 + 首登强制改密；创建人 ≠ 被创建人（平台岗）；无角色不得建号。
     *
     * @throws com.pay.milipay.common.error.BizException 违反 §3.11.2 约束
     */
    CreatedAccount create(CreateCommand command);

    /** 编辑：登录名与所属主体不可改；手机号变更需短信验证新号。 */
    AccountView edit(EditCommand command);

    /** 停用：原因必填；交接完成才允许停用；token_version +1。 */
    AccountView disable(String tenantId, String userNo, String reason, String operator);

    /**
     * 启用：需重新绑定手机号验证；连续停用超 90 天需管理员复核；
     * 不得一键恢复旧权限。
     */
    AccountView enable(String tenantId, String userNo, String reason, boolean mobileVerified,
                       String reviewer, String operator);

    /** 锁定：失败锁定自动解除，人工锁定只能人工解锁。 */
    AccountView lock(String tenantId, String userNo, String lockReason, String operator);

    /** 解锁：必须是人工动作并留痕。 */
    AccountView unlock(String tenantId, String userNo, String operator);

    /**
     * 重置密码：随机生成，不返回明文主体外的信息；重置后强制改密 + 踢下线。
     *
     * @return 一次性初始密码（仅供下发通道使用，调用方不得回显到响应体）
     */
    String resetPassword(String tenantId, String userNo, String reason, String operator);

    /** 强制改密：下一次登录必须改。 */
    AccountView forcePasswordChange(String tenantId, String userNo, String operator);

    /** 离职交接：登记接手人；仍有审批中单据时拒绝。 */
    AccountView handover(String tenantId, String userNo, String toUserNo, String operator);

    /** 账号详情（含锁定/MFA/交接状态）。 */
    AccountView detail(String tenantId, String userNo);

    /** 开启/关闭 MFA。平台岗不允许关闭。 */
    AccountView setMfa(String tenantId, String userNo, String secret, boolean enabled,
                       String operator);
}
