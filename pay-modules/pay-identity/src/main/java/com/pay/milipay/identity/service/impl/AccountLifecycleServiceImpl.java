package com.pay.milipay.identity.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.identity.domain.AccountLifecycle;
import com.pay.milipay.identity.domain.LoginLockPolicy;
import com.pay.milipay.identity.domain.MfaPolicy;
import com.pay.milipay.identity.domain.MobileCodec;
import com.pay.milipay.identity.domain.PasswordPolicy;
import com.pay.milipay.identity.mapper.AccountLifecycleMapper;
import com.pay.milipay.identity.mapper.IdentityMapper;
import com.pay.milipay.identity.mapper.PasswordHistoryMapper;
import com.pay.milipay.identity.repository.model.PasswordHistoryPO;
import com.pay.milipay.identity.service.AccountLifecycleService;
import com.pay.milipay.identity.service.LoginAttemptService;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * §3.11.2 B-13 账号生命周期实现。
 *
 * <p>约束判定全部委派给 {@code AccountLifecycle} / {@code PasswordPolicy} / {@code MfaPolicy}，
 * 本类只负责编排与落库——这样单测可以直接测规则，不必拉起仓储。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class AccountLifecycleServiceImpl implements AccountLifecycleService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PWD_ALPHABET =
            "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789!@#$%&*";

    private final AccountLifecycleMapper lifecycleMapper;
    private final IdentityMapper identityMapper;
    private final PasswordHistoryMapper passwordHistory;
    private final PasswordEncoder passwordEncoder;
    /** F12：管理员解锁必须同步清 login_fail_counter，否则 failCount>=10 的 manual 锁会立即复锁。 */
    private final LoginAttemptService loginAttemptService;

    /** F12：TOTP 密钥信封加密（pay-crypto）；未装配（单测）时按明文兼容。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.crypto.SecretCipher>
            secretCipherProvider;

    public AccountLifecycleServiceImpl(AccountLifecycleMapper lifecycleMapper,
                                       IdentityMapper identityMapper,
                                       PasswordHistoryMapper passwordHistory,
                                       PasswordEncoder passwordEncoder,
                                       LoginAttemptService loginAttemptService) {
        this.lifecycleMapper = lifecycleMapper;
        this.identityMapper = identityMapper;
        this.passwordHistory = passwordHistory;
        this.passwordEncoder = passwordEncoder;
        this.loginAttemptService = loginAttemptService;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public CreatedAccount create(CreateCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        AccountLifecycle.assertCreateAllowed(command.creatorUserNo(), command.loginName(),
                command.ownerType(), command.roleCodes());
        // §3.11.2：创建人 ≠ 被创建人，按账号对象比较（先查创建人登录名，再与新登录名比）
        if (command.creatorUserNo() != null && !command.creatorUserNo().isBlank()) {
            String creatorLogin = lifecycleMapper.findLoginName(command.tenantId(),
                    command.creatorUserNo());
            AccountLifecycle.assertCreatorNotSelf(creatorLogin, command.loginName(),
                    command.ownerType());
        }
        // §3.11.2：明文手机号只在此处转哈希/掩码，明文不落库、不进日志
        String mobileHash = command.mobile() == null || command.mobile().isBlank()
                ? command.mobileHash() : MobileCodec.hash(command.mobile());
        String mobileMask = command.mobile() == null || command.mobile().isBlank()
                ? command.mobileMask() : MobileCodec.mask(command.mobile());
        // 第 584 行：手机号全局唯一（跨主体重复即拒绝，且不泄露归属主体）
        assertMobileGloballyUnique(command.tenantId(), mobileHash);
        if (lifecycleMapper.findByLoginName(command.tenantId(), command.loginName()) != null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "同一主体下登录名已存在: " + command.loginName());
        }
        String userNo = "U" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        String initialPassword = randomPassword();
        lifecycleMapper.insertAccount(userNo, command.tenantId(), command.ownerType(),
                command.ownerNo(), command.loginName(), command.realName(), mobileHash, mobileMask,
                LocalDateTime.now(), passwordEncoder.encode(initialPassword),
                command.creatorUserNo() == null ? "system" : command.creatorUserNo());
        bindRoles(command.tenantId(), userNo, command.roleCodes(), command.creatorUserNo());
        saveHistory(command.tenantId(), userNo, passwordEncoder.encode(initialPassword),
                command.creatorUserNo(), "INIT");
        return new CreatedAccount(userNo, command.tenantId(), command.loginName(),
                initialPassword, true);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public AccountView edit(EditCommand command) {
        String tenantId = resolveTenant(command.tenantId(), command.userNo());
        AccountView current = detail(tenantId, command.userNo());
        AccountLifecycle.assertEditable(current.loginName(), command.newLoginName(),
                current.ownerType(), command.newOwnerType());
        String newMobileHash = command.mobile() == null || command.mobile().isBlank()
                ? command.newMobileHash() : MobileCodec.hash(command.mobile());
        String newMobileMask = command.mobile() == null || command.mobile().isBlank()
                ? command.newMobileMask() : MobileCodec.mask(command.mobile());
        boolean mobileChanging = newMobileHash != null && !newMobileHash.isBlank();
        if (mobileChanging) {
            // 第 591 行：手机号变更需短信验证新号
            AccountLifecycle.assertMobileChangeVerified(command.newMobileVerified());
            assertMobileGloballyUnique(tenantId, newMobileHash);
        }
        lifecycleMapper.updateProfile(tenantId, command.userNo(),
                command.realName(),
                mobileChanging ? newMobileHash : null,
                mobileChanging ? newMobileMask : null,
                mobileChanging ? LocalDateTime.now() : null, command.operator());
        return detail(tenantId, command.userNo());
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public AccountView disable(String tenantId, String userNo, String reason, String operator) {
        tenantId = resolveTenant(tenantId, userNo);
        AccountView current = detail(tenantId, userNo);
        AccountLifecycle.assertDisableReason(reason);
        // 第 597 行 / 验收要点 6：交接完成才允许停用
        long pending = lifecycleMapper.countPendingApprovals(tenantId);
        AccountLifecycle.assertHandoverDoneBeforeDisable(current.handoverTo(), pending);
        // 第 592、599 行：token_version +1，已登录会话下一次请求即 401
        lifecycleMapper.updateStatusAndBumpToken(tenantId, userNo,
                AccountLifecycle.Status.DISABLED.name(), null, null, reason,
                LocalDateTime.now(), operator);
        lifecycleMapper.revokeSessions(userNo, "DISABLED", LocalDateTime.now());
        return detail(tenantId, userNo);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public AccountView enable(String tenantId, String userNo, String reason, boolean mobileVerified,
                              String reviewer, String operator) {
        tenantId = resolveTenant(tenantId, userNo);
        AccountView current = detail(tenantId, userNo);
        // 第 593 行：启用需重新绑定手机号验证
        AccountLifecycle.assertEnableVerified(mobileVerified);
        // 第 593 行：连续停用超 90 天需管理员复核
        AccountLifecycle.assertReviewProvided(current.disabledAt(), LocalDateTime.now(), reviewer);
        lifecycleMapper.updateStatusAndBumpToken(tenantId, userNo,
                AccountLifecycle.Status.ACTIVE.name(), null, null, reason, null, operator);
        // 第 593 行禁止项：不恢复旧权限——角色保持现状，只改状态
        return detail(tenantId, userNo);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public AccountView lock(String tenantId, String userNo, String lockReason, String operator) {
        tenantId = resolveTenant(tenantId, userNo);
        LoginLockPolicy.LockReason reason = "MANUAL".equalsIgnoreCase(lockReason)
                ? LoginLockPolicy.LockReason.MANUAL
                : "RISK".equalsIgnoreCase(lockReason)
                        ? LoginLockPolicy.LockReason.RISK
                        : LoginLockPolicy.LockReason.FAIL_COUNT;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime until = AccountLifecycle.autoUnlockAtFor(reason, now);
        lifecycleMapper.updateStatusAndBumpToken(tenantId, userNo,
                AccountLifecycle.Status.LOCKED.name(), reason.name(), until, null, null, operator);
        lifecycleMapper.revokeSessions(userNo, "DISABLED", now);
        return detail(tenantId, userNo);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public AccountView unlock(String tenantId, String userNo, String operator) {
        tenantId = resolveTenant(tenantId, userNo);
        // 第 594 行：人工锁定只能人工解锁并留痕
        AccountLifecycle.assertManualUnlockOperator(operator);
        AccountView view = detail(tenantId, userNo);
        lifecycleMapper.updateLock(tenantId, userNo, null, null, 0, operator);
        // F12 P1-5：清 login_fail_counter（计数键=loginName），否则 manual 锁（failCount>=10）解锁后立即复锁
        if (view.loginName() != null && !view.loginName().isBlank()) {
            loginAttemptService.recordSuccess(view.loginName());
        }
        lifecycleMapper.updateStatusAndBumpToken(tenantId, userNo,
                AccountLifecycle.Status.ACTIVE.name(), null, null, null, null, operator);
        return detail(tenantId, userNo);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public String resetPassword(String tenantId, String userNo, String reason, String operator) {
        tenantId = resolveTenant(tenantId, userNo);
        if (reason == null || reason.isBlank()) {
            // 第 595 行必填"原因、重置方式"
            throw new BizException(CommonErrorCode.PARAM_MISSING, "重置密码原因必填（§3.11.2）");
        }
        detail(tenantId, userNo);
        String newPassword = randomPassword();
        String encoded = passwordEncoder.encode(newPassword);
        LocalDateTime now = LocalDateTime.now();
        // 第 595 行：重置后强制改密 + 踢下线；token_version +1
        lifecycleMapper.resetPassword(tenantId, userNo, encoded, now, operator);
        lifecycleMapper.revokeSessions(userNo, "PWD_CHANGED", now);
        saveHistory(tenantId, userNo, encoded, operator, "RESET");
        return newPassword;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public AccountView forcePasswordChange(String tenantId, String userNo, String operator) {
        tenantId = resolveTenant(tenantId, userNo);
        detail(tenantId, userNo);
        lifecycleMapper.forcePasswordChange(tenantId, userNo, operator);
        return detail(tenantId, userNo);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public AccountView handover(String tenantId, String userNo, String toUserNo, String operator) {
        tenantId = resolveTenant(tenantId, userNo);
        if (toUserNo == null || toUserNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "接手人必填（§3.11.2）");
        }
        if (toUserNo.equals(userNo)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "接手人不能是自己");
        }
        // 接手人必须是同主体内的账号
        if (lifecycleMapper.findOwnerType(tenantId, toUserNo) == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "接手人账号不存在");
        }
        long pending = lifecycleMapper.countPendingApprovals(tenantId);
        if (pending > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "仍有 " + pending + " 件审批中单据未转派或撤回，交接未完成（§3.11.2）");
        }
        lifecycleMapper.updateHandover(tenantId, userNo, toUserNo, LocalDateTime.now(), operator);
        return detail(tenantId, userNo);
    }

    @Override
    public AccountView detail(String tenantId, String userNo) {
        if (userNo == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        tenantId = resolveTenant(tenantId, userNo);
        Map<String, Object> row = lifecycleMapper.findDetail(tenantId, userNo);
        if (row == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return new AccountView(userNo, tenantId, str(row, "ownerType"), str(row, "loginName"),
                str(row, "realName"), str(row, "mobileMask"), str(row, "status"),
                str(row, "lockReason"), null, intOf(row, "failCount"),
                bool(row, "pwdMustChange"), null, null, str(row, "handoverTo"),
                bool(row, "mfaEnabled"));
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public AccountView setMfa(String tenantId, String userNo, String secret, boolean enabled,
                              String operator) {
        tenantId = resolveTenant(tenantId, userNo);
        AccountView current = detail(tenantId, userNo);
        MfaPolicy.Domain domain = domainOf(current.ownerType());
        if (MfaPolicy.mandatory(domain) && !enabled) {
            // 平台岗强制 TOTP，不允许关闭
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "平台岗必须开启 TOTP，不允许关闭（§3.11.5）");
        }
        boolean hasSecret = secret != null && !secret.isBlank();
        if (MfaPolicy.mandatory(domain)) {
            MfaPolicy.assertLoginAllowed(domain, enabled, hasSecret);
        }
        // F12：密钥只存密文（AAD=租户）；未装配 cipher（单测）时保留明文以兼容旧数据。
        String stored = secret;
        if (hasSecret) {
            com.pay.milipay.crypto.SecretCipher cipher = secretCipherProvider == null
                    ? null : secretCipherProvider.getIfAvailable();
            if (cipher != null && !secret.startsWith("v1.")) {
                stored = cipher.encrypt(tenantId, secret);
            }
        }
        lifecycleMapper.updateMfa(tenantId, userNo, stored, enabled, operator);
        return detail(tenantId, userNo);
    }

    /** 校验新密码不重复最近 3 次（供改密流程复用）。 */
    public void assertNotReusedPassword(String userNo, String rawPassword) {
        PasswordPolicy.assertStrength(rawPassword);
        List<String> history = lifecycleMapper.findRecentPasswordHashes(
                userNo, PasswordPolicy.HISTORY_DEPTH);
        boolean reused = history.stream()
                .anyMatch(hash -> hash != null && passwordEncoder.matches(rawPassword, hash));
        PasswordPolicy.assertNotInHistory(reused);
    }

    private void assertMobileGloballyUnique(String tenantId, String mobileHash) {
        if (mobileHash == null || mobileHash.isBlank()) {
            return;
        }
        long other = lifecycleMapper.countMobileInOtherTenants(tenantId, mobileHash);
        long same = lifecycleMapper.countMobileInTenant(tenantId, mobileHash);
        if (other > 0 || same > 0) {
            // 第 650 行验收要点 4：提示"手机号已被占用"，不泄露归属主体
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "手机号已被占用");
        }
    }

    /**
     * 解析租户：前端新契约只传 account_no（= user_no）时，平台入口按账号反查租户。
     * 租户入口仍以令牌为准（控制器已限制 dataScope），这里只补缺失值，不接受跨租户参数。
     */
    private String resolveTenant(String tenantId, String userNo) {
        if (tenantId != null && !tenantId.isBlank()) {
            return tenantId;
        }
        String resolved = userNo == null ? null : lifecycleMapper.findTenantIdByUserNo(userNo);
        if (resolved == null || resolved.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户或账号必填");
        }
        return resolved;
    }

    private void bindRoles(String tenantId, String userNo, List<String> roleCodes, String operator) {
        for (String roleCode : roleCodes) {
            if (roleCode == null || roleCode.isBlank()) {
                continue;
            }
            Long roleId = identityMapper.findRoleId(tenantId, roleCode);
            if (roleId == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "角色不存在: " + roleCode);
            }
            identityMapper.insertUserRole(tenantId, userNo, roleId, operator);
        }
    }

    private void saveHistory(String tenantId, String userNo, String encodedHash, String operator,
                             String reason) {
        if (passwordHistory == null) {
            return;
        }
        PasswordHistoryPO po = new PasswordHistoryPO();
        po.tenantId = tenantId;
        po.userNo = userNo;
        po.passwordHash = encodedHash;
        po.setBy = operator;
        po.reason = reason;
        passwordHistory.insert(po);
    }

    private static MfaPolicy.Domain domainOf(String ownerType) {
        if ("PLATFORM".equalsIgnoreCase(ownerType)) {
            return MfaPolicy.Domain.PLATFORM;
        }
        if ("SP".equalsIgnoreCase(ownerType)) {
            return MfaPolicy.Domain.SERVICE_PROVIDER;
        }
        if ("DIRECT".equalsIgnoreCase(ownerType)) {
            return MfaPolicy.Domain.DIRECT_MERCHANT;
        }
        return MfaPolicy.Domain.MERCHANT;
    }

    /** 随机初始密码：保证满足 ≥10 位 + 四类字符（比策略要求多一类，避免边界）。 */
    static String randomPassword() {
        StringBuilder sb = new StringBuilder(16);
        sb.append("Ab1!");
        for (int i = 4; i < 16; i++) {
            sb.append(PWD_ALPHABET.charAt(RANDOM.nextInt(PWD_ALPHABET.length())));
        }
        return sb.toString();
    }

    private static String str(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? null : v.toString();
    }

    private static int intOf(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v instanceof Number n ? n.intValue() : 0;
    }

    private static boolean bool(Map<String, Object> row, String key) {
        Object v = row.get(key);
        if (v instanceof Boolean b) {
            return b;
        }
        if (v instanceof Number n) {
            return n.intValue() != 0;
        }
        return false;
    }
}
