package com.pay.milipay.identity.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * §3.11.2 / §3.11.5 / §3.11.6（B-13/B-14/B-15）账号生命周期持久化。
 *
 * <p>SQL 全部在 {@code mapper/identity/AccountLifecycleMapper.xml}：
 * F10 §12.1 #9 规定 mapper 接口不得使用注解 SQL（例外只有 pay-access）。</p>
 */
@Mapper
public interface AccountLifecycleMapper {

    Map<String, Object> findByLoginName(@Param("tenantId") String tenantId,
                                        @Param("loginName") String loginName);

    /** 手机号全局唯一：跨主体查（第 584 行）。 */
    long countMobileInOtherTenants(@Param("tenantId") String tenantId,
                                   @Param("mobileHash") String mobileHash);

    long countMobileInTenant(@Param("tenantId") String tenantId,
                             @Param("mobileHash") String mobileHash);

    /** 同一主体下是否已有某角色的激活账号（§3.11.1"主体必有管理员"）。 */
    long countActiveAccountsWithRole(@Param("tenantId") String tenantId,
                                     @Param("roleCode") String roleCode);

    /** 该账号名下审批中/执行中的单据数（第 597 行"交接完成才允许停用"）。 */
    long countPendingApprovals(@Param("tenantId") String tenantId);

    int insertAccount(@Param("userNo") String userNo, @Param("tenantId") String tenantId,
                      @Param("ownerType") String ownerType, @Param("ownerNo") String ownerNo,
                      @Param("loginName") String loginName, @Param("realName") String realName,
                      @Param("mobileHash") String mobileHash,
                      @Param("mobileMask") String mobileMask,
                      @Param("mobileVerifiedAt") LocalDateTime mobileVerifiedAt,
                      @Param("passwordHash") String passwordHash,
                      @Param("createdBy") String createdBy);

    int updateStatusAndBumpToken(@Param("tenantId") String tenantId,
                                 @Param("userNo") String userNo,
                                 @Param("status") String status,
                                 @Param("lockReason") String lockReason,
                                 @Param("lockedUntil") LocalDateTime lockedUntil,
                                 @Param("disabledReason") String disabledReason,
                                 @Param("disabledAt") LocalDateTime disabledAt,
                                 @Param("operator") String operator);

    int updateLock(@Param("tenantId") String tenantId, @Param("userNo") String userNo,
                   @Param("lockReason") String lockReason,
                   @Param("lockedUntil") LocalDateTime lockedUntil,
                   @Param("failCount") int failCount, @Param("operator") String operator);

    int resetPassword(@Param("tenantId") String tenantId, @Param("userNo") String userNo,
                      @Param("passwordHash") String passwordHash,
                      @Param("changedAt") LocalDateTime changedAt,
                      @Param("operator") String operator);

    int forcePasswordChange(@Param("tenantId") String tenantId, @Param("userNo") String userNo,
                            @Param("operator") String operator);

    int updateHandover(@Param("tenantId") String tenantId, @Param("userNo") String userNo,
                       @Param("toUserNo") String toUserNo, @Param("at") LocalDateTime at,
                       @Param("operator") String operator);

    int updateProfile(@Param("tenantId") String tenantId, @Param("userNo") String userNo,
                      @Param("realName") String realName,
                      @Param("mobileHash") String mobileHash,
                      @Param("mobileMask") String mobileMask,
                      @Param("verifiedAt") LocalDateTime verifiedAt,
                      @Param("operator") String operator);

    int updateMfa(@Param("tenantId") String tenantId, @Param("userNo") String userNo,
                  @Param("secret") String secret, @Param("enabled") boolean enabled,
                  @Param("operator") String operator);

    /** 最近 N 条密码哈希（新→旧），用于"不得与最近 3 次相同"。 */
    List<String> findRecentPasswordHashes(@Param("userNo") String userNo,
                                          @Param("limit") int limit);

    String findOwnerType(@Param("tenantId") String tenantId, @Param("userNo") String userNo);

    /** 创建人账号对象比较：按 user_no 查登录名，避免把账号标识与登录名混为一谈。 */
    String findLoginName(@Param("tenantId") String tenantId, @Param("userNo") String userNo);

    /** 前端只传 account_no 时按账号反查租户（平台域入口用；租户入口仍以令牌为准）。 */
    String findTenantIdByUserNo(@Param("userNo") String userNo);

    /** 账号详情（按 user_no，不是 login_name）。 */
    Map<String, Object> findDetail(@Param("tenantId") String tenantId,
                                   @Param("userNo") String userNo);

    /** 撤销该账号全部未失效会话（停用/改密/重置后立即失效）。 */
    int revokeSessions(@Param("userNo") String userNo, @Param("reason") String reason,
                       @Param("at") LocalDateTime at);
}
