package com.pay.milipay.identity.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * §3.11.3 账号目录 / §3.9 租户自建角色 / §3.11.5 找回密码与会话的持久化。
 *
 * <p>SQL 全部在 {@code mapper/identity/IdentityGovernanceMapper.xml}；
 * 排序字段只走 XML 白名单 choose，不拼接用户输入。</p>
 */
@Mapper
public interface IdentityGovernanceMapper {

    /** 账号目录分页：q 为已净化的参数（tenantId/keyword/.../sort/order/cursor）。 */
    List<Map<String, Object>> searchAccountRows(@Param("q") Map<String, Object> q);

    long countAccountRows(@Param("q") Map<String, Object> q);

    /** 批量停用：token_version +1，已登录会话下一次请求即失效。 */
    int batchDisable(@Param("tenantId") String tenantId,
                     @Param("userNos") List<String> userNos,
                     @Param("reason") String reason,
                     @Param("operator") String operator,
                     @Param("now") LocalDateTime now);

    /** 批量停用后撤销会话。 */
    int batchRevokeSessions(@Param("userNos") List<String> userNos,
                            @Param("reason") String reason,
                            @Param("now") LocalDateTime now);

    Map<String, Object> findAccountBrief(@Param("userNo") String userNo);

    /** 批量改角色前校验：账号属于同一主体。 */
    long countAccountsInTenant(@Param("tenantId") String tenantId,
                               @Param("userNos") List<String> userNos);

    int deleteUserRolesBatch(@Param("tenantId") String tenantId,
                             @Param("userNos") List<String> userNos);

    int insertUserRoleBatch(@Param("tenantId") String tenantId,
                            @Param("userNos") List<String> userNos,
                            @Param("roleId") Long roleId,
                            @Param("operator") String operator);

    /** 会话设备列表（§3.11.5 平台岗可配多会话但需列出设备）。 */
    List<Map<String, Object>> listActiveSessions(@Param("userNo") String userNo);

    /** 单账号默认单会话：登录时撤销该账号其它未失效会话。 */
    int revokeOtherSessions(@Param("userNo") String userNo,
                            @Param("keepSessionId") String keepSessionId,
                            @Param("reason") String reason);

    // ---------------- 租户自建角色 ----------------

    Map<String, Object> findRoleByCode(@Param("tenantId") String tenantId,
                                       @Param("roleCode") String roleCode);

    List<Map<String, Object>> findManagedRoles(@Param("tenantId") String tenantId);

    List<String> findRolePermissions(@Param("tenantId") String tenantId,
                                     @Param("roleId") Long roleId);

    /** 该主体管理员角色的权限集合（自建角色的上界）。 */
    List<String> findAdminPermissions(@Param("tenantId") String tenantId,
                                      @Param("ownerType") String ownerType);

    int insertRole(@Param("tenantId") String tenantId, @Param("ownerType") String ownerType,
                   @Param("roleCode") String roleCode, @Param("roleName") String roleName,
                   @Param("remark") String remark, @Param("operator") String operator);

    int updateRole(@Param("tenantId") String tenantId, @Param("roleCode") String roleCode,
                   @Param("roleName") String roleName, @Param("remark") String remark,
                   @Param("operator") String operator);

    int updateRoleStatus(@Param("tenantId") String tenantId, @Param("roleCode") String roleCode,
                         @Param("status") String status, @Param("operator") String operator);

    int deleteRolePermissions(@Param("tenantId") String tenantId,
                              @Param("roleId") Long roleId);

    int insertRolePermission(@Param("tenantId") String tenantId, @Param("roleId") Long roleId,
                             @Param("permCode") String permCode, @Param("operator") String operator);

    long countAccountsWithRoleId(@Param("tenantId") String tenantId,
                                 @Param("roleId") Long roleId);

    Integer findMaxRoleVersion(@Param("tenantId") String tenantId,
                               @Param("roleId") Long roleId);

    int insertRoleVersion(@Param("tenantId") String tenantId, @Param("roleId") Long roleId,
                          @Param("versionNo") int versionNo,
                          @Param("permCodesJson") String permCodesJson,
                          @Param("beforeJson") String beforeJson,
                          @Param("afterJson") String afterJson,
                          @Param("operator") String operator,
                          @Param("affectedAccounts") int affectedAccounts);

    List<Map<String, Object>> findRoleVersions(@Param("tenantId") String tenantId,
                                               @Param("roleCode") String roleCode);

    /** 已发布权限白名单（permission_code.status='PUBLISHED'）。 */
    List<String> findPublishedPermissions();

    // ---------------- 找回密码一次性令牌 ----------------

    int insertResetToken(@Param("requestNo") String requestNo,
                         @Param("tenantId") String tenantId,
                         @Param("userNo") String userNo,
                         @Param("tokenHash") String tokenHash,
                         @Param("expireAt") LocalDateTime expireAt,
                         @Param("approver") String approver,
                         @Param("requestIp") String requestIp);

    Map<String, Object> findResetToken(@Param("tokenHash") String tokenHash);

    int markResetTokenUsed(@Param("id") Long id, @Param("usedAt") LocalDateTime usedAt);
}
