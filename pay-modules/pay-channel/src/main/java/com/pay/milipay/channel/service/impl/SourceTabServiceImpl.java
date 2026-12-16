package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.Update;
import com.pay.milipay.channel.service.*;
import com.pay.milipay.channel.repository.model.CostVersionPO;
import com.pay.milipay.channel.repository.model.SourceAppidPO;
import com.pay.milipay.channel.repository.model.SourceCapacityPO;
import com.pay.milipay.channel.repository.model.SourceHealthPO;
import com.pay.milipay.channel.repository.model.SourceParamPO;
import com.pay.milipay.channel.repository.model.SourceScenePO;
import com.pay.milipay.channel.repository.CostVersionRepository;
import com.pay.milipay.channel.repository.SourceAppidRepository;
import com.pay.milipay.channel.repository.SourceCapacityRepository;
import com.pay.milipay.channel.repository.SourceHealthRepository;
import com.pay.milipay.channel.repository.SourceParamRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.crypto.SecretCipher;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 号源五页签：容量/场景/AppID/参数/健康 + 成本版本。
 * 参数只写不读：返回 keyTail，禁止回显密钥/证书原文；成本版本只增不改。
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceTabServiceImpl implements SourceTabService {

    private final SourceCapacityRepository capacityMapper;
    private final SourceSceneRepository sceneMapper;
    private final SourceAppidRepository appidMapper;
    private final SourceParamRepository paramMapper;
    private final SourceHealthRepository healthMapper;
    private final CostVersionRepository costMapper;
    private final org.springframework.beans.factory.ObjectProvider<SecretCipher> secretCipherProvider;
    /** F14：校验场景必须落在渠道能力矩阵内。 */
    private final ChannelQueryService channelQueryService;
    /** F14：按号源取渠道编码。 */
    private final com.pay.milipay.channel.repository.SourceRepository sourceRepository;
    /** S02 收口：号源分配只读契约（实现在 pay-route）；未装配（单测）时三方一致第③步降级跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.route.SourceAllocationQueryApi> allocationQueryApiProvider;

    public SourceTabServiceImpl(SourceCapacityRepository capacityMapper, SourceSceneRepository sceneMapper,
                            SourceAppidRepository appidMapper, SourceParamRepository paramMapper,
                            SourceHealthRepository healthMapper, CostVersionRepository costMapper,
                            org.springframework.beans.factory.ObjectProvider<SecretCipher> secretCipherProvider,
                            ChannelQueryService channelQueryService,
                            com.pay.milipay.channel.repository.SourceRepository sourceRepository) {
        this.capacityMapper = capacityMapper;
        this.sceneMapper = sceneMapper;
        this.appidMapper = appidMapper;
        this.paramMapper = paramMapper;
        this.healthMapper = healthMapper;
        this.costMapper = costMapper;
        this.secretCipherProvider = secretCipherProvider;
        this.channelQueryService = channelQueryService;
        this.sourceRepository = sourceRepository;
    }

    public SourceCapacityPO capacity(String sourceNo) {
        return capacityMapper.selectOne(new Query<SourceCapacityPO>().eq("source_no", sourceNo));
    }

    public void saveCapacity(CapacityCommand c) {
        SourceCapacityPO po = c.id() == null ? capacityMapper.selectOne(
                new Query<SourceCapacityPO>().eq("source_no", c.sourceNo()))
                : capacityMapper.selectById(c.id());
        if (po == null) po = new SourceCapacityPO();
        po.sourceNo = c.sourceNo();
        po.ownerTenantId = c.ownerTenantId();
        po.singleLimit = c.singleLimit();
        po.dailyLimit = c.dailyLimit();
        po.monthlyLimit = c.monthlyLimit();
        po.tpsLimit = c.tpsLimit();
        po.warnThreshold = c.warnThreshold() == null ? 80 : c.warnThreshold();
        po.tempLimit = c.tempLimit();
        po.tempExpireAt = c.tempExpireAt();
        // §4.3：常规变更次日 00:00 生效；临时提额（immediate=true）即时生效并留痕。
        // 本轮只记录生效时点语义，不引入容量版本表——延迟生效的强制执行需版本化，登记为遗留。
        po.effectiveFrom = Boolean.TRUE.equals(c.immediate())
                ? LocalDateTime.now()
                : LocalDate.now().plusDays(1).atStartOfDay();
        po.auditBy = c.operator();
        po.auditNo = c.approvalNo();
        if (po.id == null) capacityMapper.insert(po); else capacityMapper.update(po, new Update<SourceCapacityPO>().eq("id", po.id).eq("owner_tenant_id", po.ownerTenantId));
    }

    public List<SourceScenePO> scenes(String sourceNo) {
        return sceneMapper.selectList(new Query<SourceScenePO>()
                .eq("source_no", sourceNo).orderByAsc("scene_code"));
    }

    /**
     * §4.3 场景三态：未申请（NONE）/ 已申请待回执（APPLIED_PENDING_RECEIPT）/ 已开通（OPENED）。
     *
     * <p><b>回执是唯一开通依据</b>：opened=1 但没有回执时不再抛错，而是落
     * {@code opened=0 + APPLIED_PENDING_RECEIPT}——待回执不得显示为已开通，也不得进路由候选集。
     * 只有带回执号才置 OPENED/opened=1。</p>
     */
    public void saveScene(SceneCommand c) {
        if (c.sourceNo() == null || c.sourceNo().isBlank()
                || c.sceneCode() == null || c.sceneCode().isBlank()) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.PARAM_MISSING,
                    "号源与场景编码不能为空");
        }
        boolean requestOpen = c.opened() != null && c.opened() == 1;
        boolean hasReceipt = c.receiptNo() != null && !c.receiptNo().isBlank();
        boolean opened = requestOpen && hasReceipt;
        com.pay.milipay.channel.repository.model.SourcePO source = sourceRepository.selectOne(
                new Query<com.pay.milipay.channel.repository.model.SourcePO>()
                        .eq("source_no", c.sourceNo()));
        if (source == null) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.RESOURCE_NOT_FOUND, "号源不存在");
        }
        // F14②：申请开通的场景必须在该渠道能力矩阵内（待回执也一样，否则申请必然被驳回）
        if (requestOpen && channelQueryService != null) {
            java.util.Set<String> capabilities = channelQueryService.capabilities(source.channelCode);
            if (capabilities == null || !capabilities.contains(c.sceneCode())) {
                throw new com.pay.milipay.common.error.BizException(
                        com.pay.milipay.common.error.CommonErrorCode.CHANNEL_PRODUCT_NOT_OPEN,
                        "渠道不支持该场景: " + c.sceneCode());
            }
        }
        SourceScenePO po = c.id() == null ? new SourceScenePO() : sceneMapper.selectById(c.id());
        if (po == null) throw new IllegalArgumentException("scene not found");
        po.sourceNo = c.sourceNo();
        po.ownerTenantId = c.ownerTenantId();
        po.sceneCode = c.sceneCode();
        po.opened = opened ? 1 : 0;
        po.receiptNo = c.receiptNo();
        po.applyStatus = opened ? "OPENED"
                : (requestOpen ? "APPLIED_PENDING_RECEIPT" : "NONE");
        po.openedAt = opened ? LocalDateTime.now() : po.openedAt;
        po.expireAt = c.expireAt();
        if (po.id == null) sceneMapper.insert(po); else sceneMapper.update(po, new Update<SourceScenePO>().eq("id", po.id).eq("owner_tenant_id", po.ownerTenantId));
    }

    public List<SourceAppidPO> appids(String sourceNo) {
        return appidMapper.selectList(new Query<SourceAppidPO>().eq("source_no", sourceNo));
    }

    public void saveAppid(AppidCommand c) {
        // S02 收口（39 号清单遗留 5）：AppID 绑定三方一致（应用↔号源↔分配/商户，§4.10.4 第 1089 行）
        assertAppidTripleConsistent(c);
        SourceAppidPO po = c.id() == null ? new SourceAppidPO() : appidMapper.selectById(c.id());
        if (po == null) throw new IllegalArgumentException("appid not found");
        // 更新路径：AppID 行的号源绑定向不允许直接改绑（改绑走新建，防止错绑串商户）
        if (po.id != null && po.sourceNo != null && c.sourceNo() != null
                && !po.sourceNo.equals(c.sourceNo())) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "AppID 绑定的号源（" + po.sourceNo + "）与目标号源（" + c.sourceNo()
                            + "）不一致，不允许直接改绑，请新建 AppID 绑定（§4.10.4 第 1089 行）");
        }
        po.sourceNo = c.sourceNo();
        po.ownerTenantId = c.ownerTenantId();
        po.spAppid = c.spAppid();
        po.subAppid = c.subAppid();
        po.bindStatus = c.bindStatus();
        po.boundAt = LocalDateTime.now();
        if (po.id == null) appidMapper.insert(po); else appidMapper.update(po, new Update<SourceAppidPO>().eq("id", po.id).eq("owner_tenant_id", po.ownerTenantId));
    }

    /**
     * S02 收口（39 号清单遗留 5）：saveAppid 接入三方一致校验（§4.10.4 第 1089 行）。
     *
     * <p>口径说明：{@code source_allocation} 数据在 pay-route（模块依赖单向，pay-channel
     * 不能反向依赖 {@code SourceAllocationRules}），故通过 {@link
     * com.pay.milipay.contracts.route.SourceAllocationQueryApi} 只读契约取分配关系，
     * 就地执行与 {@code SourceAllocationRules.assertTripleConsistent} 同语义的三方校验：
     * ①号源必须存在；②bind_status 值域限定 BOUND/UNBOUND/FAILED（禁止客户端直传任意值）；
     * ③bind_status=BOUND（已绑定）时，该号源必须存在归属租户一致的生效分配关系
     * （分配 tenant_id = 号源 owner_tenant_id），否则三方不一致拒绝。分配契约未装配
     * （单测/过渡期）时降级跳过 ③ 并 warn——与管理端配置入口的既有降级口径一致。</p>
     */
    private void assertAppidTripleConsistent(AppidCommand c) {
        if (c.sourceNo() == null || c.sourceNo().isBlank()
                || c.ownerTenantId() == null || c.ownerTenantId().isBlank()) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.PARAM_MISSING,
                    "号源与归属租户不能为空（三方一致 §4.10.4 第 1089 行）");
        }
        if (c.bindStatus() != null && !List.of("BOUND", "UNBOUND", "FAILED").contains(c.bindStatus())) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.PARAM_MISSING,
                    "bind_status 只能是 BOUND / UNBOUND / FAILED: " + c.bindStatus());
        }
        com.pay.milipay.channel.repository.model.SourcePO source = sourceRepository.selectOne(
                new Query<com.pay.milipay.channel.repository.model.SourcePO>()
                        .eq("source_no", c.sourceNo()).last("LIMIT 1"));
        if (source == null) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.RESOURCE_NOT_FOUND, "号源不存在");
        }
        boolean bound = "BOUND".equalsIgnoreCase(c.bindStatus());
        if (!bound) {
            return;
        }
        com.pay.milipay.contracts.route.SourceAllocationQueryApi allocationApi =
                allocationQueryApiProvider == null ? null : allocationQueryApiProvider.getIfAvailable();
        if (allocationApi == null) {
            return;
        }
        boolean allocated = allocationApi.activeBySource(c.sourceNo()).stream()
                .anyMatch(a -> c.ownerTenantId().equals(a.tenantId()));
        if (!allocated) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "sub_appid 绑定缺乏生效分配关系（号源 " + c.sourceNo() + " 在归属租户 "
                            + c.ownerTenantId() + " 下无 ACTIVE 分配），三方不一致"
                            + "（§4.10.4 第 1089 行）");
        }
    }

    public ParamView param(String sourceNo) {
        SourceParamPO po = paramMapper.selectOne(new Query<SourceParamPO>().eq("source_no", sourceNo));
        if (po == null) return null;
        return new ParamView(po.sourceNo, po.spMchNo, po.keyTail, po.certExpireAt,
                po.notifyUrl, po.timeoutMs, po.retryTimes, po.paramVersion, po.closeSeconds);
    }

    public void saveParam(ParamCommand c) {
        SourceParamPO po = c.id() == null ? paramMapper.selectOne(
                new Query<SourceParamPO>().eq("source_no", c.sourceNo()))
                : paramMapper.selectById(c.id());
        if (po == null) po = new SourceParamPO();
        po.sourceNo = c.sourceNo();
        po.ownerTenantId = c.ownerTenantId();
        po.spMchNo = c.spMchNo();
        // M-10：只接受明文，服务端加密；客户端不得直传密文/证书原文。
        if (c.keyPlain() != null && !c.keyPlain().isBlank()) {
            requireOwnerTenant(po.ownerTenantId);
            po.keyCipher = requireCipher().encrypt(po.ownerTenantId, c.keyPlain());
            po.keyTail = keySuffix(c.keyPlain());
        }
        if (c.certPlain() != null && !c.certPlain().isBlank()) {
            requireOwnerTenant(po.ownerTenantId);
            po.certCipher = requireCipher().encrypt(po.ownerTenantId, c.certPlain());
        }
        po.certExpireAt = c.certExpireAt();
        po.notifyUrl = c.notifyUrl();
        po.timeoutMs = c.timeoutMs() == null ? 3000 : c.timeoutMs();
        po.retryTimes = c.retryTimes() == null ? 0 : c.retryTimes();
        po.closeSeconds = c.closeSeconds();
        po.paramVersion = c.paramVersion();
        if (po.id == null) paramMapper.insert(po); else paramMapper.update(po, new Update<SourceParamPO>().eq("id", po.id).eq("owner_tenant_id", po.ownerTenantId));
    }

    public List<SourceHealthPO> health(String sourceNo) {
        return healthMapper.selectList(new Query<SourceHealthPO>()
                .eq("source_no", sourceNo).orderByDesc("stat_date").last("LIMIT 30"));
    }

    public List<CostVersionPO> costVersions(String sourceNo) {
        return costMapper.selectList(new Query<CostVersionPO>()
                .eq("source_no", sourceNo).orderByDesc("effective_from"));
    }

    public void saveCost(CostCommand c) {
        // CHN-04：同一渠道/号源只允许一个 EFFECTIVE 版本；新版本入库前先把旧版置 EXPIRED。
        Update<CostVersionPO> closeOld = new Update<CostVersionPO>()
                .eq("channel_code", c.channelCode())
                .eq("status", "EFFECTIVE")
                .set("status", "EXPIRED");
        if (c.sourceNo() == null || c.sourceNo().isBlank()) {
            closeOld.isNull("source_no");
        } else {
            closeOld.eq("source_no", c.sourceNo());
        }
        costMapper.update(null, closeOld);

        CostVersionPO po = new CostVersionPO();
        po.channelCode = c.channelCode();
        po.ownerTenantId = c.ownerTenantId();
        po.sourceNo = c.sourceNo();
        po.versionNo = c.versionNo();
        po.effectiveFrom = c.effectiveFrom();
        po.itemsJson = c.itemsJson();
        po.approvedBy = c.approvedBy();
        po.visibleScope = c.visibleScope();
        po.status = "EFFECTIVE";
        costMapper.insert(po);
    }

    private static void requireOwnerTenant(String ownerTenantId) {
        if (ownerTenantId == null || ownerTenantId.isBlank()) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.PARAM_MISSING,
                    "渠道参数缺少归属租户，禁止加密落库");
        }
    }

    private SecretCipher requireCipher() {
        SecretCipher cipher = secretCipherProvider == null ? null : secretCipherProvider.getIfAvailable();
        if (cipher == null) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "加密服务不可用，禁止保存渠道密钥/证书");
        }
        return cipher;
    }

    private static String keySuffix(String plain) {
        return plain.length() <= 4 ? plain : plain.substring(plain.length() - 4);
    }
}
