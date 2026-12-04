package com.pay.milipay.identity;

import com.pay.milipay.contracts.identity.AuthFailure;
import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityAuthException;
import com.pay.milipay.contracts.identity.SmsThrottledException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 短信登录（仅 PARTNER/MCH）。只保存手机号与验证码哈希，不落明文；验证码不写日志。
 *
 * <p><b>模拟实现（mock）</b>：当前未接真实短信网关，仅生成/校验验证码；
 * 接入真实网关时通过 sms-provider 配置切换适配器，业务语义不变。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class SmsAuthService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int EXPIRE_MINUTES = 5;
    private static final int DAILY_LIMIT = 10;
    private static final int MAX_FAIL = 5;

    private final IdentityRepository repository;
    private final boolean exposeCode;

    public SmsAuthService(IdentityRepository repository,
                          @Value("${pay.identity.expose-sms-code:false}") boolean exposeCode) {
        this.repository = repository;
        this.exposeCode = exposeCode;
    }

    public record SendResult(String maskedMobile, Optional<String> devCode) {
    }

    /**
     * 发送验证码：60 秒 1 条、每日 10 条；验证码 6 位、5 分钟有效、单次使用。
     * 账号不存在时仍返回成功但不落库，避免手机号枚举。
     */
    public SendResult send(String tenantCode, String mobile, Entry entry, String requestIp) {
        requireSmsEntry(entry);
        String tenantId = repository.findTenantIdByCode(tenantCode)
                .orElseThrow(() -> new IdentityAuthException(AuthFailure.BAD_CREDENTIALS));
        String mobileHash = sha256(mobile);
        if (repository.findUserByMobileHash(tenantId, mobileHash).isEmpty()) {
            return new SendResult(mask(mobile), Optional.empty());
        }
        Instant now = Instant.now();
        repository.findLatestSms(tenantId, mobileHash, "LOGIN").ifPresent(latest -> {
            if (latest.createdAt() != null && latest.createdAt().isAfter(now.minusSeconds(60))) {
                throw new SmsThrottledException();
            }
        });
        if (repository.countSmsToday(tenantId, mobileHash, "LOGIN") >= DAILY_LIMIT) {
            throw new SmsThrottledException();
        }
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        repository.insertSms(tenantId, mobileHash, mask(mobile), "LOGIN",
                sha256(mobileHash + ":" + code),
                repository.countSmsToday(tenantId, mobileHash, "LOGIN") + 1,
                now.plusSeconds(EXPIRE_MINUTES * 60L), requestIp);
        return new SendResult(mask(mobile), exposeCode ? Optional.of(code) : Optional.empty());
    }

    /**
     * 短信登录：验证码单次使用、5 分钟有效、错 5 次作废；平台运营端不开放。
     */
    public AuthUser login(String tenantCode, String mobile, String code, Entry entry) {
        requireSmsEntry(entry);
        String tenantId = repository.findTenantIdByCode(tenantCode)
                .orElseThrow(() -> new IdentityAuthException(AuthFailure.BAD_CREDENTIALS));
        String mobileHash = sha256(mobile);
        IdentityRepository.SmsRecord record = repository.findLatestSms(tenantId, mobileHash, "LOGIN")
                .orElseThrow(() -> new IdentityAuthException(AuthFailure.BAD_CREDENTIALS));
        Instant now = Instant.now();
        if (record.usedAt() != null || record.expireAt().isBefore(now) || record.failCount() >= MAX_FAIL) {
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        if (!sha256(mobileHash + ":" + code).equals(record.codeHash())) {
            repository.incrementSmsFail(record.id());
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        repository.markSmsUsed(record.id());
        IdentityRepository.UserRecord user = repository.findUserByMobileHash(tenantId, mobileHash)
                .orElseThrow(() -> new IdentityAuthException(AuthFailure.BAD_CREDENTIALS));
        if (!"ACTIVE".equals(user.status())) {
            throw new IdentityAuthException(AuthFailure.DISABLED);
        }
        List<String> roles = repository.findRoles(tenantId, user.userNo());
        List<String> permissions = repository.findPermissions(tenantId, user.userNo());
        repository.recordLogin(user.userNo(), tenantId, entry.name(), "SMS", true, null, null, null);
        return new AuthUser(user.userNo(), tenantId, user.ownerType(), user.loginName(), roles, permissions, user.pwdMustChange());
    }

    private void requireSmsEntry(Entry entry) {
        if (entry != Entry.PARTNER && entry != Entry.MCH) {
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
    }

    static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("sha256 failure", e);
        }
    }

    static String mask(String mobile) {
        if (mobile == null || mobile.length() < 7) return "***";
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }
}
