package com.pay.milipay.identity.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.identity.domain.MobileCodec;
import com.pay.milipay.identity.domain.PasswordPolicy;
import com.pay.milipay.identity.domain.PasswordResetPolicy;
import com.pay.milipay.identity.mapper.AccountLifecycleMapper;
import com.pay.milipay.identity.mapper.IdentityGovernanceMapper;
import com.pay.milipay.identity.mapper.IdentityMapper;
import com.pay.milipay.identity.service.PasswordResetService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 找回密码实现（§3.11.5）。
 *
 * <p>安全口径：验证码 5 分钟有效、错 5 次作废、单次使用；令牌 15 分钟有效、一次性；
 * 平台岗必须第二管理员审批且审批人 ≠ 申请人；重置成功后 token_version +1 并撤销全部会话。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int CODE_EXPIRE_MINUTES = 5;
    private static final int DAILY_LIMIT = 10;
    private static final int MAX_FAIL = 5;
    private static final String SCENE = "FORGOT";

    private final IdentityMapper identityMapper;
    private final IdentityGovernanceMapper governanceMapper;
    private final AccountLifecycleMapper lifecycleMapper;
    private final PasswordEncoder passwordEncoder;
    private final boolean exposeCode;

    public PasswordResetServiceImpl(IdentityMapper identityMapper,
                                    IdentityGovernanceMapper governanceMapper,
                                    AccountLifecycleMapper lifecycleMapper,
                                    PasswordEncoder passwordEncoder,
                                    @Value("${pay.identity.expose-sms-code:false}") boolean exposeCode) {
        this.identityMapper = identityMapper;
        this.governanceMapper = governanceMapper;
        this.lifecycleMapper = lifecycleMapper;
        this.passwordEncoder = passwordEncoder;
        this.exposeCode = exposeCode;
    }

    @Override
    public SendResult sendCode(String tenantCode, String account, String mobile, String requestIp) {
        String tenantId = identityMapper.findTenantIdByCode(tenantCode);
        if (tenantId == null) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        List<Map<String, Object>> users = identityMapper.findUsers(tenantId, account);
        if (users.size() != 1) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        Map<String, Object> user = users.get(0);
        String mobileHash = MobileCodec.hash(mobile);
        List<Map<String, Object>> byMobile =
                identityMapper.findUsersByMobileHash(tenantId, mobileHash);
        boolean matches = byMobile.stream()
                .anyMatch(row -> str(user, "userNo").equals(str(row, "userNo")));
        if (!matches) {
            // 手机号与账号不匹配：不提示归属，避免枚举
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> latest = identityMapper.findLatestSmsRow(tenantId, mobileHash, SCENE);
        if (latest != null && latest.get("createdAt") instanceof java.time.LocalDateTime created
                && created.isAfter(now.minusSeconds(60))) {
            throw new BizException(CommonErrorCode.RATE_LIMITED);
        }
        if (identityMapper.countSmsToday(tenantId, mobileHash, SCENE) >= DAILY_LIMIT) {
            throw new BizException(CommonErrorCode.RATE_LIMITED);
        }
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        identityMapper.insertSms(tenantId, mobileHash, MobileCodec.mask(mobile), SCENE,
                sha256(mobileHash + ":" + code),
                identityMapper.countSmsToday(tenantId, mobileHash, SCENE) + 1,
                java.sql.Timestamp.valueOf(now.plusMinutes(CODE_EXPIRE_MINUTES)),
                requestIp);
        return new SendResult(MobileCodec.mask(mobile),
                exposeCode ? Optional.of(code) : Optional.empty());
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public ConfirmResult confirm(String tenantCode, String account, String approver, String code,
                                 String requestIp) {
        String tenantId = identityMapper.findTenantIdByCode(tenantCode);
        if (tenantId == null) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        List<Map<String, Object>> users = identityMapper.findUsers(tenantId, account);
        if (users.size() != 1) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        Map<String, Object> user = users.get(0);
        String userNo = str(user, "userNo");
        String mobileHash = findMobileHash(tenantId, userNo);
        if (mobileHash == null) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        Map<String, Object> sms = identityMapper.findLatestSmsRow(tenantId, mobileHash, SCENE);
        if (sms == null) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        long smsId = ((Number) sms.get("id")).longValue();
        java.time.LocalDateTime expireAt = localDateTime(sms.get("expireAt"));
        int failCount = sms.get("failCount") instanceof Number n ? n.intValue() : 0;
        if (sms.get("usedAt") != null || expireAt == null
                || expireAt.isBefore(LocalDateTime.now()) || failCount >= MAX_FAIL) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        if (!sha256(mobileHash + ":" + code).equals(sms.get("codeHash"))) {
            identityMapper.incrementSmsFail(smsId);
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        identityMapper.markSmsUsed(smsId);
        boolean platform = "PLATFORM".equalsIgnoreCase(str(user, "ownerType"));
        PasswordResetPolicy.assertApproval(platform, account, approver);
        String token = randomToken();
        String requestNo = "PR" + System.currentTimeMillis()
                + UUID.randomUUID().toString().substring(0, 4);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expire = PasswordResetPolicy.expiryFrom(now);
        governanceMapper.insertResetToken(requestNo, tenantId, userNo, sha256(token), expire,
                approver, requestIp);
        return new ConfirmResult(requestNo, token, expire);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public void reset(String token, String newPassword) {
        if (token == null || token.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "重置令牌必填");
        }
        Map<String, Object> row = governanceMapper.findResetToken(sha256(token));
        if (row == null) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        LocalDateTime now = LocalDateTime.now();
        PasswordResetPolicy.assertTokenUsable(localDateTime(row.get("expireAt")),
                localDateTime(row.get("usedAt")), now);
        PasswordPolicy.assertStrength(newPassword);
        String userNo = str(row, "userNo");
        List<String> history = lifecycleMapper.findRecentPasswordHashes(userNo,
                PasswordPolicy.HISTORY_DEPTH);
        boolean reused = PasswordPolicy.trimHistory(history).stream()
                .anyMatch(hash -> hash != null && passwordEncoder.matches(newPassword, hash));
        PasswordPolicy.assertNotInHistory(reused);
        String encoded = passwordEncoder.encode(newPassword);
        // changePassword 内部 token_version +1；再撤销全部会话
        identityMapper.changePassword(userNo, encoded);
        identityMapper.revokeUserSessions(userNo);
        governanceMapper.markResetTokenUsed(((Number) row.get("id")).longValue(), now);
    }

    /** 按账号读取手机号哈希：找回流程只用于短信场景，不接受前端传入哈希。 */
    private String findMobileHash(String tenantId, String userNo) {
        return identityMapper.findMobileHash(userNo);
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("sha256 failure", e);
        }
    }

    private static String str(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? null : value.toString();
    }

    private static LocalDateTime localDateTime(Object value) {
        if (value instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (value instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return null;
    }
}
