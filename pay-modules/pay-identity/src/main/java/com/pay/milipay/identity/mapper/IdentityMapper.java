package com.pay.milipay.identity.mapper;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 身份域最小持久化。查询只用于登录/会话/me，复杂查询走服务层。
 */
@Mapper
public interface IdentityMapper {

    
    List<Map<String, Object>> findUsers(@Param("tenantId") String tenantId,
                                        @Param("loginName") String loginName);

    
    String findTenantIdByCode(@Param("tenantCode") String tenantCode);

    
    List<Map<String, Object>> findUsersByMobileHash(@Param("tenantId") String tenantId, @Param("mobileHash") String mobileHash);

    
    String findPasswordHash(@Param("userNo") String userNo);

    String findMobileHash(@Param("userNo") String userNo);

    
    int changePassword(@Param("userNo") String userNo, @Param("passwordHash") String passwordHash);

    
    int revokeUserSessions(@Param("userNo") String userNo);

    
    Map<String, Object> findLatestSms(@Param("tenantId") String tenantId,
                                      @Param("mobileHash") String mobileHash,
                                      @Param("scene") String scene);

    
    Map<String, Object> findLatestSmsRow(@Param("tenantId") String tenantId,
                                         @Param("mobileHash") String mobileHash,
                                         @Param("scene") String scene);

    
    int countSmsToday(@Param("tenantId") String tenantId,
                      @Param("mobileHash") String mobileHash,
                      @Param("scene") String scene);

    
    int insertSms(@Param("tenantId") String tenantId, @Param("mobileHash") String mobileHash,
                  @Param("mobileMask") String mobileMask, @Param("scene") String scene,
                  @Param("codeHash") String codeHash, @Param("sendCount") int sendCount,
                  @Param("expireAt") Timestamp expireAt, @Param("requestIp") String requestIp);

    
    int incrementSmsFail(@Param("id") long id);

    
    int markSmsUsed(@Param("id") long id);

    
    Map<String, Object> findLease(@Param("tenantId") String tenantId);

    
    List<String> findRoles(@Param("tenantId") String tenantId, @Param("userNo") String userNo);

    
    List<String> findPermissions(@Param("tenantId") String tenantId, @Param("userNo") String userNo);

    
    Map<String, Object> findMe(@Param("userNo") String userNo);

    
    Integer findTokenVersion(@Param("userNo") String userNo);

    
    int insertSession(@Param("sessionId") String sessionId, @Param("tenantId") String tenantId,
                      @Param("userNo") String userNo, @Param("entry") String entry,
                      @Param("tokenHash") String tokenHash, @Param("issuedAt") Timestamp issuedAt,
                      @Param("expireAt") Timestamp expireAt, @Param("tokenVersion") int tokenVersion);

    
    int countActiveSession(@Param("sessionId") String sessionId, @Param("tokenHash") String tokenHash,
                           @Param("tokenVersion") int tokenVersion);

    
    int revokeSession(@Param("sessionId") String sessionId, @Param("reason") String reason);

    /** §3.11.5：单账号默认单会话，登录时撤销该账号其它会话。 */
    int revokeOtherSessions(@Param("userNo") String userNo,
                            @Param("keepSessionId") String keepSessionId,
                            @Param("reason") String reason);

    List<Map<String, Object>> listActiveSessions(@Param("userNo") String userNo);

    
    int refreshSession(@Param("sessionId") String sessionId, @Param("tokenHash") String tokenHash,
                       @Param("expireAt") Timestamp expireAt);

    
    int insertLoginLog(@Param("userNo") String userNo, @Param("tenantId") String tenantId,
                       @Param("entry") String entry, @Param("loginType") String loginType,
                       @Param("result") String result, @Param("failReason") String failReason,
                       @Param("ip") String ip, @Param("userAgent") String userAgent);

    /** 平台治理账号分页（P-OP-11）。roles 用 GROUP_CONCAT 返回，前端按逗号拆分。 */
    
    List<Map<String, Object>> findAccountPage(@Param("tenantId") String tenantId,
                                              @Param("status") String status,
                                              @Param("keyword") String keyword,
                                              @Param("limit") int limit,
                                              @Param("offset") long offset);

    
    long countAccounts(@Param("tenantId") String tenantId,
                       @Param("status") String status,
                       @Param("keyword") String keyword);

    
    List<Map<String, Object>> findRoleList(@Param("tenantId") String tenantId);

    int insertStaff(@Param("userNo") String userNo, @Param("tenantId") String tenantId,
                    @Param("loginName") String loginName, @Param("passwordHash") String passwordHash);

    Long findRoleId(@Param("tenantId") String tenantId, @Param("roleCode") String roleCode);

    int deleteUserRoles(@Param("tenantId") String tenantId, @Param("userNo") String userNo);

    int insertUserRole(@Param("tenantId") String tenantId, @Param("userNo") String userNo,
                       @Param("roleId") Long roleId, @Param("grantedBy") String grantedBy);

    int updateStaffStatus(@Param("tenantId") String tenantId, @Param("userNo") String userNo,
                          @Param("status") String status);

    Map<String, Object> findStaff(@Param("tenantId") String tenantId, @Param("userNo") String userNo);

    /** F08：按主体（服务商/商户）查账号，用于停用级联。 */
    List<String> findUserNosByOwner(@Param("tenantId") String tenantId,
                                    @Param("ownerType") String ownerType,
                                    @Param("ownerNo") String ownerNo);
}
