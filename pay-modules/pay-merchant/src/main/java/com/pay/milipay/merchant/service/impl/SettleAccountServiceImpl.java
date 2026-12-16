package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.DualConfirmationApi;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.SettlementAccountRepository;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.SettlementAccountPO;
import com.pay.milipay.merchant.repository.model.SpProfilePO;
import com.pay.milipay.merchant.service.SettleAccountService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F09：结算账户申请/复核/T+1 生效。
 *
 * <p>安全约束：户名必须与主体名称一致（本期只比营业执照/公司名）；账号与户名只存密文，
 * 查询用掩码与哈希盲索引；复核必须由另一登录会话通过 {@link DualConfirmationApi} 确认。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class SettleAccountServiceImpl implements SettleAccountService {

    private static final String SCENE = "SETTLE_ACCOUNT_REVIEW";
    private static final String PENDING = "PENDING";
    private static final String EFFECTIVE = "EFFECTIVE";
    private static final String DISABLED = "DISABLED";

    private final SettlementAccountRepository accountRepository;
    private final MchProfileRepository mchProfileRepository;
    private final SpProfileRepository spProfileRepository;
    private final ObjectProvider<SecretCipher> cipherProvider;
    private final ObjectProvider<DualConfirmationApi> dualConfirmationProvider;

    /** S03：结算账户变更冷静期（小时），默认 24。 */
    @org.springframework.beans.factory.annotation.Value(
            "${pay.merchant.settle-account.cooldown-hours:24}")
    private long cooldownHours;

    public SettleAccountServiceImpl(SettlementAccountRepository accountRepository,
                                    MchProfileRepository mchProfileRepository,
                                    SpProfileRepository spProfileRepository,
                                    ObjectProvider<SecretCipher> cipherProvider,
                                    ObjectProvider<DualConfirmationApi> dualConfirmationProvider) {
        this.accountRepository = accountRepository;
        this.mchProfileRepository = mchProfileRepository;
        this.spProfileRepository = spProfileRepository;
        this.cipherProvider = cipherProvider;
        this.dualConfirmationProvider = dualConfirmationProvider;
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    public AccountView apply(ApplyCommand command) {
        validate(command);
        // S03：同一主体两次变更之间需过冷静期（默认 24 小时，可配置）
        com.pay.milipay.merchant.domain.policy.SettlementChangePolicy.assertCoolingOff(
                accountRepository.selectLastAppliedAt(command.tenantId(), command.ownerType(),
                        command.ownerNo()),
                LocalDateTime.now(), cooldownHours);
        String ownerName = lockOwnerName(command.tenantId(), command.ownerType(), command.ownerNo());
        if (!normalize(ownerName).equals(normalize(command.accountName()))) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "户名与主体名称不一致，不允许绑定结算账户");
        }
        if (accountRepository.selectPendingForUpdate(command.tenantId(), command.ownerType(),
                command.ownerNo()) != null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "该主体已有待复核的结算账户申请，请先处理");
        }
        SecretCipher cipher = requireCipher();
        LocalDateTime now = LocalDateTime.now();
        SettlementAccountPO po = new SettlementAccountPO();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        po.createdBy = blankToDefault(command.operator(), "system");
        po.accountId = "SA" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = command.tenantId();
        po.ownerType = command.ownerType().toUpperCase(Locale.ROOT);
        po.ownerNo = command.ownerNo();
        po.bankName = command.bankName();
        po.accountNameCipher = cipher.encrypt(command.tenantId(), command.accountName());
        po.accountNoCipher = cipher.encrypt(command.tenantId(), command.accountNo());
        po.accountNoMask = mask(command.accountNo());
        po.accountNoHash = sha256(command.accountNo());
        po.status = PENDING;
        // 裁决 14：T+1 生效（次日 0 点起可打款）
        po.effectiveAt = now.toLocalDate().plusDays(1).atStartOfDay();
        po.applicant = blankToDefault(command.operator(), "system");
        po.appliedAt = now;
        po.remark = command.remark();
        accountRepository.insert(po);
        return view(po);
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    public AccountView review(ReviewCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.accountId())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SettlementAccountPO found = accountRepository.selectByAccountId(
                command.tenantId(), command.accountId());
        if (found == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        SettlementAccountPO po = accountRepository.selectPendingForUpdate(found.tenantId,
                found.ownerType, found.ownerNo);
        if (po == null || !command.accountId().equals(po.accountId) || po.reviewedAt != null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有待复核的结算账户申请可复核");
        }
        DualConfirmationApi dual = dualConfirmationProvider == null
                ? null : dualConfirmationProvider.getIfAvailable();
        if (dual == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "双人确认服务不可用");
        }
        // F09 P2（37 号报告 §5 F09）：复核人不得与申请人为同一操作员——
        // 双人确认的第一道闸在服务层显式收紧，避免完全依赖上游编排。
        String reviewer = blankToDefault(command.operator(), "system");
        if (po.applicant != null && po.applicant.equals(reviewer)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "复核人不得与申请人相同: " + reviewer);
        }
        dual.assertConfirmed(SCENE, command.tenantId() + ":" + command.accountId(),
                command.confirmationId(), command.operator());
        po.confirmationId = command.confirmationId();
        po.reviewedAt = LocalDateTime.now();
        po.verifyResult = "NAME_MATCHED";
        po.updatedBy = blankToDefault(command.operator(), "system");
        po.updatedAt = po.reviewedAt;
        accountRepository.updateById(po);
        return view(po);
    }

    @Override
    @Transactional(transactionManager = "tenantTransactionManager", rollbackFor = Exception.class)
    public AccountView current(String tenantId, String ownerType, String ownerNo) {
        if (isBlank(tenantId) || isBlank(ownerType) || isBlank(ownerNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String type = ownerType.toUpperCase(Locale.ROOT);
        LocalDateTime now = LocalDateTime.now();
        SettlementAccountPO effective = accountRepository.selectEffectiveForUpdate(tenantId, type, ownerNo);
        SettlementAccountPO pending = accountRepository.selectPendingForUpdate(tenantId, type, ownerNo);
        if (pending != null && pending.reviewedAt != null && pending.effectiveAt != null
                && !pending.effectiveAt.isAfter(now)) {
            if (effective != null) {
                effective.status = DISABLED;
                effective.updatedAt = now;
                accountRepository.updateById(effective);
            }
            pending.status = EFFECTIVE;
            pending.updatedAt = now;
            accountRepository.updateById(pending);
            return view(pending);
        }
        return effective == null ? null : view(effective);
    }

    @Override
    public List<AccountView> listPending(String tenantId) {
        if (isBlank(tenantId)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return accountRepository.selectPendingByTenant(tenantId).stream().map(this::view).toList();
    }

    @Override
    public OwnerView query(String tenantId, String ownerType, String ownerNo) {
        AccountView current = current(tenantId, ownerType, ownerNo);
        List<AccountView> pending = accountRepository.selectPendingByTenant(tenantId).stream()
                .filter(po -> ownerType != null && ownerType.equalsIgnoreCase(po.ownerType))
                .filter(po -> ownerNo != null && ownerNo.equals(po.ownerNo))
                .map(this::view).toList();
        return new OwnerView(current, pending);
    }

    /** 锁定主体行后再取名称：同一主体的并发申请被串行化。 */
    private String lockOwnerName(String tenantId, String ownerType, String ownerNo) {
        String type = ownerType.toUpperCase(Locale.ROOT);
        if ("SP".equals(type)) {
            SpProfilePO sp = spProfileRepository.selectOne(new Query<SpProfilePO>()
                    .eq("tenant_id", ownerNo).last("FOR UPDATE"));
            if (sp == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "服务商不存在");
            }
            return sp.spName;
        }
        if ("MCH".equals(type) || "DIRECT".equals(type)) {
            MchProfilePO mch = mchProfileRepository.selectOne(new Query<MchProfilePO>()
                    .eq("tenant_id", tenantId).eq("mch_no", ownerNo).last("FOR UPDATE"));
            if (mch == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在");
            }
            return mch.mchName;
        }
        throw new BizException(CommonErrorCode.PARAM_MISSING, "ownerType 只能是 SP / MCH / DIRECT");
    }

    private SecretCipher requireCipher() {
        SecretCipher cipher = cipherProvider == null ? null : cipherProvider.getIfAvailable();
        if (cipher == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "敏感字段加密服务不可用，禁止保存结算账户");
        }
        return cipher;
    }

    private static void validate(ApplyCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.ownerType())
                || isBlank(command.ownerNo()) || isBlank(command.bankName())
                || isBlank(command.accountName()) || isBlank(command.accountNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "租户、主体、开户行、户名、账号必填");
        }
    }

    private AccountView view(SettlementAccountPO po) {
        return new AccountView(po.accountId, po.tenantId, po.ownerType, po.ownerNo, po.bankName,
                po.accountNoMask, po.status, po.effectiveAt, po.reviewedAt, po.verifyResult);
    }

    private static String mask(String accountNo) {
        String trimmed = accountNo.trim();
        if (trimmed.length() <= 4) {
            return "****";
        }
        return "****" + trimmed.substring(trimmed.length() - 4);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("sha256 unavailable", e);
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToDefault(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }
}

