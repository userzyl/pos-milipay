package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.service.*;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 商户只读契约实现，供 trade/risk/settle 使用；查询显式带 tenant 谓词，避免跨租户。
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantQueryServiceImpl implements MerchantQueryService, MerchantQueryApi {

    private static final Logger log = LoggerFactory.getLogger(MerchantQueryServiceImpl.class);

    private final MchProfileRepository mchProfileMapper;
    private final com.pay.milipay.merchant.repository.SettlementAccountRepository settlementAccountMapper;
    private final com.pay.milipay.merchant.repository.MerchantLimitRepository merchantLimitMapper;

    /** F08：服务商状态查询；未装配（单测）时 spStatus 返回 empty。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.SpProfileRepository spProfileRepository;

    /** S04：直连签约状态透出；委托 DirectMerchantService（§7.1.1 未签约返回"未签约"）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private DirectMerchantService directMerchantService;

    /** P-D3：商户详情展示最近进件状态与签约链接；未装配（单测）时字段为空。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.ApplymentRepository applymentRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.crypto.SecretCipher secretCipher;

    /** S04/§6.12.3：资质台账只读数据源；未装配（单测/旧部署）时 hasExpiredQualification 返回 false。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.MerchantQualificationRepository
            merchantQualificationRepository;

    /** F09：划付读取前惰性触发结算账户 T+1 生效。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.merchant.service.SettleAccountService>
            settleAccountServiceProvider;

    public MerchantQueryServiceImpl(MchProfileRepository mchProfileMapper,
                                com.pay.milipay.merchant.repository.SettlementAccountRepository
                                        settlementAccountMapper,
                                com.pay.milipay.merchant.repository.MerchantLimitRepository
                                        merchantLimitMapper) {
        this.mchProfileMapper = mchProfileMapper;
        this.settlementAccountMapper = settlementAccountMapper;
        this.merchantLimitMapper = merchantLimitMapper;
    }

    @Override
    public Optional<MerchantSnapshot> find(String tenantId, String mchNo) {
        MchProfilePO po = mchProfileMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (po == null) return Optional.empty();
        return Optional.of(snapshot(po));
    }

    @Override
    public java.util.Optional<MerchantSnapshot> findPrimaryByTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) return java.util.Optional.empty();
        // 商户租户按单商户建模（26 T-75：tenant_id = 本商户 mch_no）；多行属数据异常，fail-closed。
        java.util.List<MchProfilePO> rows = mchProfileMapper.selectList(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).orderByAsc("id").last("LIMIT 2"));
        if (rows.size() != 1) return java.util.Optional.empty();
        MchProfilePO po = rows.get(0);
        return java.util.Optional.of(snapshot(po));
    }

    /** P-D3：附加最近进件状态、签约链接（解密后返回前端转二维码）与待账户验证标记。 */
    private MerchantSnapshot snapshot(MchProfilePO po) {
        String applymentState = null;
        String signUrl = null;
        boolean needVerify = false;
        if (applymentRepository != null) {
            var applyment = applymentRepository.selectLatestByMch(po.tenantId, po.mchNo);
            if (applyment != null) {
                applymentState = applyment.reportStatus;
                needVerify = "ACCOUNT_NEED_VERIFY".equalsIgnoreCase(applyment.reportStatus);
                if (applyment.signUrlCipher != null && secretCipher != null) {
                    try {
                        signUrl = secretCipher.decrypt(po.tenantId, applyment.signUrlCipher);
                    } catch (RuntimeException ignored) {
                        signUrl = null;
                    }
                }
            }
        }
        return new MerchantSnapshot(po.mchNo, po.tenantId, po.spNo, po.status, po.entryMode,
                po.categoryCode, po.riskLevel, po.reportStatus, applymentState, signUrl,
                needVerify);
    }

    @Override
    public java.util.List<MerchantSnapshot> listBySp(String tenantId, String spNo) {
        if (tenantId == null || tenantId.isBlank() || spNo == null || spNo.isBlank()) {
            return java.util.List.of();
        }
        // M-01：tenant_id = mch_no；服务商查名下商户用 tenant_id=self OR sp_no=self_sp_no 双支。
        return mchProfileMapper.selectList(new Query<MchProfilePO>()
                        .and(w -> w.eq("tenant_id", tenantId).or().eq("sp_no", spNo))
                        .orderByAsc("id")).stream()
                .map(po -> new MerchantSnapshot(po.mchNo, po.tenantId, po.spNo, po.status,
                        po.entryMode, po.categoryCode, po.riskLevel, po.reportStatus)).toList();
    }

    @Override
    public java.util.Optional<LimitSnapshot> limits(String tenantId, String mchNo) {
        com.pay.milipay.merchant.repository.model.MerchantLimitPO po = merchantLimitMapper.selectOne(
                new Query<com.pay.milipay.merchant.repository.model.MerchantLimitPO>()
                        .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                        .le("effective_from", java.time.LocalDateTime.now())
                        .orderByDesc("effective_from").orderByDesc("id").last("LIMIT 1"));
        if (po == null) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new LimitSnapshot(po.singleLimit, po.dailyLimit,
                po.monthlyLimit));
    }

    @Override
    public java.util.Optional<String> spStatus(String spNo) {
        if (spNo == null || spNo.isBlank() || "0".equals(spNo) || spProfileRepository == null) {
            return java.util.Optional.empty();
        }
        com.pay.milipay.merchant.repository.model.SpProfilePO po =
                spProfileRepository.selectOne(new Query<com.pay.milipay.merchant.repository.model.SpProfilePO>()
                        .eq("tenant_id", spNo).eq("sp_no", spNo).last("LIMIT 1"));
        return po == null || po.status == null ? java.util.Optional.empty()
                : java.util.Optional.of(po.status);
    }

    /**
     * 掩码口径（F09 P2，契约 javadoc 同口径）：{@code accountNo} 必须传
     * {@code account_no_mask}（SettleAccountService.mask 产物，形如 "****1234"），
     * 传全号一律判无效（fail-closed）。防御：入参长度超过掩码形态（>8 字符，掩码恒为
     * "****"+尾 4 位或纯 "****"）即直接判无效并 warn，不落库查询。
     */
    @Override
    public boolean payoutAccountValid(String tenantId, String accountNo) {
        if (tenantId == null || tenantId.isBlank() || accountNo == null || accountNo.isBlank()) {
            return false;
        }
        if (accountNo.length() > 8) {
            // 超过掩码形态 = 疑似传了全号：判无效并留痕，绝不把全号当掩码比对。
            log.warn("payoutAccountValid rejected over-length account param "
                    + "(must be account_no_mask) tenant={} len={}", tenantId, accountNo.length());
            return false;
        }
        // F09：划付只认已生效账户；PENDING/DISABLED 不得视为可打款账户。
        // 生效由 current() 惰性触发；划付读取前先触发一次，避免"已复核但无人查询"永远 PENDING。
        triggerSettleAccountEffective(tenantId);
        Long count = settlementAccountMapper.selectCount(
                new Query<com.pay.milipay.merchant.repository.model.SettlementAccountPO>()
                        .eq("tenant_id", tenantId)
                        .eq("account_no_mask", accountNo)
                        .eq("status", "EFFECTIVE"));
        return count != null && count > 0;
    }

    /** F09：划付读取前触发一次结算账户 T+1 生效（避免已复核账户永远 PENDING）。 */
    private void triggerSettleAccountEffective(String tenantId) {
        com.pay.milipay.merchant.service.SettleAccountService service = settleAccountServiceProvider == null
                ? null : settleAccountServiceProvider.getIfAvailable();
        if (service == null) {
            return;
        }
        for (String ownerType : java.util.List.of("MERCHANT", "DIRECT_MERCHANT", "SERVICE_PROVIDER")) {
            try {
                service.current(tenantId, ownerType, tenantId);
            } catch (RuntimeException e) {
                log.warn("settle account lazy effective failed tenant={} type={} reason={}",
                        tenantId, ownerType, e.getMessage());
            }
        }
    }

    /**
     * S04：直连商户 signedAndActive 透出——查询能力委托 DirectMerchantService
     * （direct_profile 渠道商户号 + 协议版本 + 有效期）；服务未装配（单测/旧部署）
     * 返回 false（fail-closed）。
     */
    @Override
    public boolean signedAndActive(String tenantId, String mchNo) {
        if (tenantId == null || tenantId.isBlank() || mchNo == null || mchNo.isBlank()
                || directMerchantService == null) {
            return false;
        }
        try {
            return directMerchantService.signedAndActive(tenantId, mchNo);
        } catch (RuntimeException e) {
            // 查询异常不得放行：fail-closed
            return false;
        }
    }

    /**
     * S04/§6.12.3 过期处置（39 号清单遗留 4）：存在任一 status=EXPIRED 资质即 true
     * （保守口径，映射数据缺失注明见契约 javadoc）；台账仓库未装配/查询异常返回 false
     * （闸门默认值不误杀正常交易）。
     */
    @Override
    public boolean hasExpiredQualification(String tenantId, String mchNo) {
        if (tenantId == null || tenantId.isBlank() || mchNo == null || mchNo.isBlank()
                || merchantQualificationRepository == null) {
            return false;
        }
        try {
            Long count = merchantQualificationRepository.selectCount(
                    new com.pay.milipay.merchant.repository.Query<
                            com.pay.milipay.merchant.repository.model.MerchantQualificationPO>()
                            .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                            .eq("status", "EXPIRED")
                            // §6.12.3 分型处置：执照/法人身份证过期禁止新增交易；
                            // 开户许可过期只禁结算、类目证过期只关类目，不能一律拦截交易。
                            .in("qual_type", java.util.List.of("LICENSE", "LEGAL_ID")));
            return count != null && count > 0;
        } catch (RuntimeException e) {
            log.warn("hasExpiredQualification query failed tenant={} mch={}: {}",
                    tenantId, mchNo, e.getMessage());
            return false;
        }
    }
}
