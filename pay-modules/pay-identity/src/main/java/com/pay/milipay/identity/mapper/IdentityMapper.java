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

    @Select("""
            SELECT user_no AS userNo, tenant_id AS tenantId, owner_type AS ownerType,
                   login_name AS loginName, password_hash AS passwordHash,
                   status AS status, token_version AS tokenVersion,
                   pwd_must_change AS pwdMustChange
            FROM sys_user
            WHERE tenant_id = #{tenantId} AND login_name = #{loginName}
            LIMIT 2
            """)
    List<Map<String, Object>> findUsers(@Param("tenantId") String tenantId,
                                        @Param("loginName") String loginName);

    @Select("SELECT tenant_id FROM tenant_lease WHERE tenant_code = #{tenantCode} LIMIT 1")
    String findTenantIdByCode(@Param("tenantCode") String tenantCode);

    @Select("""
            SELECT user_no AS userNo, tenant_id AS tenantId, owner_type AS ownerType,
                   login_name AS loginName, password_hash AS passwordHash,
                   status AS status, token_version AS tokenVersion,
                   pwd_must_change AS pwdMustChange
            FROM sys_user
            WHERE tenant_id = #{tenantId} AND mobile_hash = #{mobileHash} AND status = 'ACTIVE'
            LIMIT 2
            """)
    List<Map<String, Object>> findUsersByMobileHash(@Param("tenantId") String tenantId, @Param("mobileHash") String mobileHash);

    @Select("SELECT password_hash FROM sys_user WHERE user_no = #{userNo} LIMIT 1")
    String findPasswordHash(@Param("userNo") String userNo);

    @Update("""
            UPDATE sys_user
            SET password_hash = #{passwordHash}, pwd_must_change = 0,
                password_changed_at = NOW(3), token_version = token_version + 1
            WHERE user_no = #{userNo}
            """)
    int changePassword(@Param("userNo") String userNo, @Param("passwordHash") String passwordHash);

    @Update("""
            UPDATE user_session SET revoked_at = NOW(3), revoke_reason = 'PWD_CHANGED'
            WHERE user_id = #{userNo} AND revoked_at IS NULL
            """)
    int revokeUserSessions(@Param("userNo") String userNo);

    @Select("""
            SELECT mobile_hash AS mobileHash, code_hash AS codeHash,
                   send_count_today AS sendCountToday, fail_count AS failCount,
                   expire_at AS expireAt, used_at AS usedAt, created_at AS createdAt
            FROM sms_code
            WHERE tenant_id = #{tenantId} AND mobile_hash = #{mobileHash} AND scene = #{scene}
            ORDER BY id DESC LIMIT 1
            """)
    Map<String, Object> findLatestSms(@Param("tenantId") String tenantId,
                                      @Param("mobileHash") String mobileHash,
                                      @Param("scene") String scene);

    @Select("""
            SELECT id AS id, code_hash AS codeHash, fail_count AS failCount,
                   expire_at AS expireAt, used_at AS usedAt, created_at AS createdAt
            FROM sms_code
            WHERE tenant_id = #{tenantId} AND mobile_hash = #{mobileHash} AND scene = #{scene}
            ORDER BY id DESC LIMIT 1
            """)
    Map<String, Object> findLatestSmsRow(@Param("tenantId") String tenantId,
                                         @Param("mobileHash") String mobileHash,
                                         @Param("scene") String scene);

    @Select("""
            SELECT COUNT(*) FROM sms_code
            WHERE tenant_id = #{tenantId} AND mobile_hash = #{mobileHash}
              AND scene = #{scene} AND created_at >= CURDATE()
            """)
    int countSmsToday(@Param("tenantId") String tenantId,
                      @Param("mobileHash") String mobileHash,
                      @Param("scene") String scene);

    @Insert("""
            INSERT INTO sms_code
              (tenant_id, mobile_hash, mobile_mask, scene, code_hash, send_count_today,
               fail_count, expire_at, request_ip, created_by)
            VALUES
              (#{tenantId}, #{mobileHash}, #{mobileMask}, #{scene}, #{codeHash}, #{sendCount},
               0, #{expireAt}, #{requestIp}, 'sms')
            """)
    int insertSms(@Param("tenantId") String tenantId, @Param("mobileHash") String mobileHash,
                  @Param("mobileMask") String mobileMask, @Param("scene") String scene,
                  @Param("codeHash") String codeHash, @Param("sendCount") int sendCount,
                  @Param("expireAt") Timestamp expireAt, @Param("requestIp") String requestIp);

    @Update("UPDATE sms_code SET fail_count = fail_count + 1 WHERE id = #{id}")
    int incrementSmsFail(@Param("id") long id);

    @Update("UPDATE sms_code SET used_at = NOW(3) WHERE id = #{id} AND used_at IS NULL")
    int markSmsUsed(@Param("id") long id);

    @Select("""
            SELECT status AS status, suspend_level AS suspendLevel
            FROM tenant_lease WHERE tenant_id = #{tenantId} LIMIT 1
            """)
    Map<String, Object> findLease(@Param("tenantId") String tenantId);

    @Select("""
            SELECT r.role_code AS roleCode
            FROM user_role ur JOIN role r ON r.id = ur.role_id
            WHERE ur.tenant_id = #{tenantId} AND ur.user_id = #{userNo} AND r.status = 'ACTIVE'
            """)
    List<String> findRoles(@Param("tenantId") String tenantId, @Param("userNo") String userNo);

    @Select("""
            SELECT DISTINCT rp.perm_code AS permCode
            FROM user_role ur
            JOIN role_permission rp ON rp.role_id = ur.role_id AND rp.tenant_id = ur.tenant_id
            WHERE ur.tenant_id = #{tenantId} AND ur.user_id = #{userNo}
            """)
    List<String> findPermissions(@Param("tenantId") String tenantId, @Param("userNo") String userNo);

    @Select("""
            SELECT user_no AS userNo, login_name AS loginName, tenant_id AS tenantId,
                   owner_type AS ownerType
            FROM sys_user WHERE user_no = #{userNo} LIMIT 1
            """)
    Map<String, Object> findMe(@Param("userNo") String userNo);

    @Select("SELECT token_version FROM sys_user WHERE user_no = #{userNo} LIMIT 1")
    Integer findTokenVersion(@Param("userNo") String userNo);

    @Insert("""
            INSERT INTO user_session
              (session_id, tenant_id, user_id, entry, refresh_token_hash, issued_at, expire_at,
               last_active_at, token_version, created_by)
            VALUES
              (#{sessionId}, #{tenantId}, #{userNo}, #{entry}, #{tokenHash}, #{issuedAt},
               #{expireAt}, #{issuedAt}, #{tokenVersion}, 'login')
            """)
    int insertSession(@Param("sessionId") String sessionId, @Param("tenantId") String tenantId,
                      @Param("userNo") String userNo, @Param("entry") String entry,
                      @Param("tokenHash") String tokenHash, @Param("issuedAt") Timestamp issuedAt,
                      @Param("expireAt") Timestamp expireAt, @Param("tokenVersion") int tokenVersion);

    @Select("""
            SELECT COUNT(*) FROM user_session
            WHERE session_id = #{sessionId} AND revoked_at IS NULL AND expire_at > NOW(3)
            """)
    int countActiveSession(@Param("sessionId") String sessionId);

    @Update("""
            UPDATE user_session SET revoked_at = NOW(3), revoke_reason = #{reason}
            WHERE session_id = #{sessionId} AND revoked_at IS NULL
            """)
    int revokeSession(@Param("sessionId") String sessionId, @Param("reason") String reason);

    @Update("""
            UPDATE user_session
            SET refresh_token_hash = #{tokenHash}, expire_at = #{expireAt}, last_active_at = NOW(3)
            WHERE session_id = #{sessionId} AND revoked_at IS NULL
            """)
    int refreshSession(@Param("sessionId") String sessionId, @Param("tokenHash") String tokenHash,
                       @Param("expireAt") Timestamp expireAt);

    @Insert("""
            INSERT INTO login_log
              (user_id, tenant_id, entry, login_type, result, fail_reason, ip, user_agent, created_by)
            VALUES
              (#{userNo}, #{tenantId}, #{entry}, #{loginType}, #{result}, #{failReason},
               #{ip}, #{userAgent}, 'login')
            """)
    int insertLoginLog(@Param("userNo") String userNo, @Param("tenantId") String tenantId,
                       @Param("entry") String entry, @Param("loginType") String loginType,
                       @Param("result") String result, @Param("failReason") String failReason,
                       @Param("ip") String ip, @Param("userAgent") String userAgent);
}
