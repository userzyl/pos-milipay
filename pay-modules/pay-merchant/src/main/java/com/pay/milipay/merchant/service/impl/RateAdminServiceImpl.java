package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.domain.RateIdentityValidator;
import com.pay.milipay.merchant.repository.ProfitRuleRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.RateVersionRepository;
import com.pay.milipay.merchant.repository.model.ProfitRulePO;
import com.pay.milipay.merchant.repository.model.RateVersionPO;
import com.pay.milipay.merchant.service.RateAdminService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 费率与分润配置实现（§5.7 / B-06）。
 *
 * <p>三条硬约束（改动前先读）：
 * <ol>
 *   <li><b>版本链只增不改</b>：每次调价新增一行，旧版本永不覆盖、永不删除（§1.2 硬规则 2）；</li>
 *   <li><b>两个待生效版本不能并存</b>：同一 (tenant, mch) 已有 PENDING/EFFECTIVE 未到期时，
 *       再次调价必须提示"存在待生效版本（生效时间 X）"，不允许并存（§5.7.6）；</li>
 *   <li><b>回滚不是删除</b>：回滚生成一个把值改回旧值的新版本，保证审计链完整。</li>
 * </ol></p>
 *
 * <p>成本构成永不出现在返回值（§5.7.1）：{@link RateView} 只有商户费率与固定费，
 * 不含 costBp / spProfitBp / platformRetainBp。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class RateAdminServiceImpl implements RateAdminService {

    private static final String DRAFT = "DRAFT";
    private static final String PENDING = "PENDING";
    private static final String EFFECTIVE = "EFFECTIVE";
    private static final String EXPIRED = "EXPIRED";
    /** §5.7.2 状态机补齐：审批中 → 已驳回（必填理由，版本链保留）。 */
    private static final String REJECTED = "REJECTED";

    private final RateVersionRepository rateRepository;
    private final ProfitRuleRepository profitRuleRepository;
    private final com.pay.milipay.merchant.repository.MchProfileRepository mchProfileRepository;
    private final com.pay.milipay.merchant.repository.SpContractRepository spContractRepository;

    /** S09 接线：操作日志（费率保存/审批/生效）；未装配/写失败降级不阻断。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.LogWriteApi>
            logWriteApiProvider;

    private void opLog(String tenantId, String action, String targetRef) {
        if (logWriteApiProvider == null) {
            return;
        }
        com.pay.milipay.contracts.govern.LogWriteApi api = logWriteApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            api.appendOpLog(new com.pay.milipay.contracts.govern.LogWriteApi.OpLogEntry(
                    tenantId, null, "rate", action, targetRef, null, null,
                    com.pay.milipay.common.trace.TraceContext.traceId()));
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(RateAdminServiceImpl.class)
                    .warn("action=OP_LOG_WRITE_FAILED op={} reason={}", action, e.getMessage());
        }
    }
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.channel.ChannelQueryApi>
            channelQueryApiProvider;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.config.PlatformConfigApi>
            platformConfigApiProvider;

    /** §5.7.4 代理分润链台账；可选装配（单测不装配时相关接口返回依赖未就绪）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.AgentProfitRuleRepository
            agentProfitRuleRepository;

    /** 代理关系（层级/上级）；可选装配。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.AgentRelationRepository agentRelationRepository;

    /** 服务商档案（名称/租户）；可选装配。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.SpProfileRepository spProfileRepository;

    public RateAdminServiceImpl(RateVersionRepository rateRepository,
                                ProfitRuleRepository profitRuleRepository) {
        this(rateRepository, profitRuleRepository, null, null, null, null);
    }

    /** F06：自助调价需要服务端成本/合同/配置来源；单测可用 2 参兼容构造。 */
    @org.springframework.beans.factory.annotation.Autowired
    public RateAdminServiceImpl(RateVersionRepository rateRepository,
                                ProfitRuleRepository profitRuleRepository,
                                com.pay.milipay.merchant.repository.MchProfileRepository mchProfileRepository,
                                com.pay.milipay.merchant.repository.SpContractRepository spContractRepository,
                                org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.channel.ChannelQueryApi>
                                        channelQueryApiProvider,
                                org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.config.PlatformConfigApi>
                                        platformConfigApiProvider) {
        this.rateRepository = rateRepository;
        this.profitRuleRepository = profitRuleRepository;
        this.mchProfileRepository = mchProfileRepository;
        this.spContractRepository = spContractRepository;
        this.channelQueryApiProvider = channelQueryApiProvider;
        this.platformConfigApiProvider = platformConfigApiProvider;
    }

    @Override
    public List<RateView> listRates(String tenantId, String mchNo) {
        Query<RateVersionPO> query = new Query<RateVersionPO>().eq("tenant_id", tenantId);
        if (mchNo != null && !mchNo.isBlank()) {
            query.eq("mch_no", mchNo);
        }
        return rateRepository.selectList(query.orderByDesc("id")).stream().map(this::toView).toList();
    }

    @Override
    public RateView detail(String tenantId, String mchNo, String versionNo) {
        return toView(requireVersion(tenantId, mchNo, versionNo));
    }

    /** 第 1 步：试算。不落库、不产生版本，只回恒等式结论与费用变化。 */
    @Override
    public TrialResult trial(TrialCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        RateIdentityValidator.Violation violation = RateIdentityValidator.check(
                new RateIdentityValidator.Check(command.targetRateBp(), command.costBp(),
                        command.spProfitBp(), command.platformRetainBp(), command.contractCapBp()));
        if (violation != null) {
            return new TrialResult(false, violation.code(), violation.message(),
                    command.targetRateBp(), "—", 0L);
        }
        int deltaBp = command.targetRateBp() - currentRateBp(command.tenantId(), command.mchNo());
        // 只做趋势提示，不做精确预测：精确金额依赖订单结构，试算阶段不做过度承诺
        String delta = deltaBp == 0 ? "无变化"
                : (deltaBp > 0 ? "上调 " : "下调 ") + RateIdentityValidator.bpToPercent(Math.abs(deltaBp));
        return new TrialResult(true, null, "恒等式校验通过", command.targetRateBp(), delta, 0L);
    }

    /** 第 2 步 + 落库：恒等式与并存版本校验后生成 DRAFT。 */
    @Override
    @Transactional
    public RateView save(SaveCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户与商户不能为空");
        }
        if (command.rateBp() < 0 || command.rateBp() > 10_000) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "费率必须在 0–10000bp");
        }
        // 费率确认书是生效硬前置（§1.2 硬规则 3），保存阶段允许先空、生效时必须补
        assertNoPendingVersion(command.tenantId(), command.mchNo(), null);
        // F06：成本/平台留存/合同上限一律取服务端数据，恒等式不通过不得保存。
        RateContext context = rateContext(command.tenantId(), command.mchNo());
        int spProfitBp = command.rateBp() - context.costBp() - context.platformRetainBp();
        RateIdentityValidator.require(new RateIdentityValidator.Check(command.rateBp(),
                context.costBp(), spProfitBp, context.platformRetainBp(), context.contractCapBp()));
        RateVersionPO po = new RateVersionPO();
        LocalDateTime now = LocalDateTime.now();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        po.createdBy = blankToDefault(command.operator(), "system");
        po.tenantId = command.tenantId();
        po.mchNo = command.mchNo();
        po.versionNo = nextVersionNo(command.tenantId(), command.mchNo());
        po.rateBp = command.rateBp();
        po.fixedFee = command.fixedFee();
        po.capFee = command.capFee();
        po.effectiveFrom = command.effectiveFrom() == null
                ? now.toLocalDate().plusDays(1).atStartOfDay() : command.effectiveFrom();
        po.status = DRAFT;
        po.confirmDocRef = command.confirmDocRef();
        po.approvedBy = command.approvedBy();
        po.costBpSnapshot = context.costBp();
        po.spProfitBpSnapshot = spProfitBp;
        po.platformRetainBpSnapshot = context.platformRetainBp();
        rateRepository.insert(po);
        opLog(po.tenantId, "RATE_SAVE", po.tenantId + ":" + po.mchNo + ":" + po.versionNo);
        return toView(po);
    }

    @Override
    @Transactional
    public RateView approve(String tenantId, String mchNo, String versionNo, String approver) {
        RateVersionPO po = requireVersion(tenantId, mchNo, versionNo);
        if (!DRAFT.equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有 DRAFT 版本可审批，当前: " + po.status);
        }
        if (isBlank(approver)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "审批人不能为空");
        }
        // F06：审批时按保存的成本快照复核恒等式与合同上限。
        requireSnapshots(po);
        po.status = PENDING;
        po.approvedBy = approver;
        po.version = po.version == null ? 1 : po.version + 1;
        po.updatedAt = LocalDateTime.now();
        rateRepository.updateById(po);
        opLog(tenantId, "RATE_APPROVE", tenantId + ":" + mchNo + ":" + versionNo);
        return toView(po);
    }

    @Override
    @Transactional
    public RateView effect(String tenantId, String mchNo, String versionNo, LocalDateTime effectAt) {
        RateVersionPO po = requireVersion(tenantId, mchNo, versionNo);
        if (!PENDING.equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有 PENDING 版本可生效，当前: " + po.status);
        }
        // 费率确认书是生效硬前置（§1.2 硬规则 3 / §5.7.2「依据」）
        if (isBlank(po.confirmDocRef)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "缺少费率确认书编号，不允许生效");
        }
        // F06：生效前按保存的成本快照复核恒等式与合同上限。
        requireSnapshots(po);
        LocalDateTime now = LocalDateTime.now();
        // 裁决 8：生效时点以保存的 effective_from 为准，请求体不再改写。
        LocalDateTime effective = po.effectiveFrom == null ? now : po.effectiveFrom;
        if (effective.isAfter(now)) {
            // 未到点保持 PENDING，拒绝本次生效（不是静默改期）。
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "未到生效时间 " + effective + "，版本保持 PENDING");
        }
        // 同对象其他 EFFECTIVE 版本置 EXPIRED（旧版本不改内容，只改状态与失效时间）
        for (RateVersionPO other : rateRepository.selectList(new Query<RateVersionPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).eq("status", EFFECTIVE))) {
            other.status = EXPIRED;
            other.updatedAt = now;
            rateRepository.updateById(other);
        }
        po.status = EFFECTIVE;
        po.effectiveFrom = effective;
        po.updatedAt = now;
        rateRepository.updateById(po);
        opLog(tenantId, "RATE_EFFECT", tenantId + ":" + mchNo + ":" + versionNo);
        return toView(po);
    }

    /** 第 5 步：回滚生成新版本；不删除任何历史版本（§5.7.6「回滚」）。 */
    @Override
    @Transactional
    public RateView rollback(String tenantId, String mchNo, String targetVersionNo, String operator,
                             String reason) {
        RateVersionPO target = requireVersion(tenantId, mchNo, targetVersionNo);
        assertNoPendingVersion(tenantId, mchNo, null);
        RateVersionPO created = new RateVersionPO();
        LocalDateTime now = LocalDateTime.now();
        created.version = 0;
        created.createdAt = now;
        created.updatedAt = now;
        created.createdBy = blankToDefault(operator, "system");
        created.tenantId = tenantId;
        created.mchNo = mchNo;
        created.versionNo = nextVersionNo(tenantId, mchNo);
        created.rateBp = target.rateBp;
        created.fixedFee = target.fixedFee;
        created.capFee = target.capFee;
        created.effectiveFrom = now.toLocalDate().plusDays(1).atStartOfDay();
        created.status = PENDING;
        created.confirmDocRef = target.confirmDocRef;
        created.approvedBy = blankToDefault(operator, "system");
        // F06：回滚沿用目标版本的成本快照，保证 effect 时仍可复核恒等式。
        created.costBpSnapshot = target.costBpSnapshot;
        created.spProfitBpSnapshot = target.spProfitBpSnapshot;
        created.platformRetainBpSnapshot = target.platformRetainBpSnapshot;
        rateRepository.insert(created);
        return toView(created);
    }

    /** 批量：任一失败整单拒绝，不做部分成功。 */
    @Override
    @Transactional
    public List<RateView> batch(BatchCommand command) {
        if (command == null || command.items() == null || command.items().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "批量调价不能为空");
        }
        List<RateView> views = new ArrayList<>();
        for (SaveCommand item : command.items()) {
            views.add(save(item));
        }
        return views;
    }

    @Override
    @Transactional
    public RateView selfAdjust(String spTenantId, String mchTenantId, String mchNo, int requestedBp,
                               String operator) {
        // F06：边界一律取服务端数据，请求体不再提供 floor/cap/step。
        com.pay.milipay.merchant.repository.model.MchProfilePO mch =
                mchProfileRepository == null ? null : mchProfileRepository.selectOne(
                        new Query<com.pay.milipay.merchant.repository.model.MchProfilePO>()
                                .eq("tenant_id", mchTenantId).eq("mch_no", mchNo)
                                .last("LIMIT 1"));
        com.pay.milipay.merchant.domain.policy.MerchantOwnershipPolicy.requireOwned(
                mch, mchTenantId, mchNo, spTenantId);

        RateContext context = rateContextForSp(spTenantId);
        com.pay.milipay.contracts.config.PlatformConfigApi config =
                platformConfigApiProvider == null ? null : platformConfigApiProvider.getIfAvailable();
        if (config == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "平台配置不可用");
        }
        int stepBp = (int) config.valueAsLong("rate.self_adjust_step_bp", spTenantId).orElse(1L);
        // F06：按该商户实际可用号源（source_allocation ACTIVE）的最低成本核定下限。
        // 无分配/未实现返回 empty 时直接拒绝（fail-closed），禁止回退服务商全量最低价，
        // 否则多号源商户可能被低于实际成本定价。
        var channelQuery = channelQueryApiProvider == null ? null
                : channelQueryApiProvider.getIfAvailable();
        if (channelQuery == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "号源成本查询不可用");
        }
        int costBp = channelQuery.lowestCostBpForMerchant(mchNo, spTenantId).orElseThrow(
                () -> new BizException(CommonErrorCode.PARAM_INVALID,
                        "该商户无可用号源成本数据，无法核定费率下限"));
        int floorBp = costBp + context.platformRetainBp();
        int capBp = context.contractCapBp();
        RateIdentityValidator.Violation violation =
                RateIdentityValidator.checkSelfService(requestedBp, floorBp, capBp, stepBp);
        if (violation != null) {
            // 越界直接拒绝，不静默截断（§5.7.5）
            throw new BizException(CommonErrorCode.PARAM_MISSING, violation.message());
        }
        RateView view = save(new SaveCommand(mchTenantId, mchNo, requestedBp, 0L, null, null,
                null, operator, "SP:" + spTenantId));
        // F06：save 已按服务端数据落三列快照，这里无需重复写。
        return view;
    }

    // ===== 分润规则（公司层）=====

    @Override
    public List<ProfitRuleView> listProfitRules(String spTenantId, String spNo) {
        Query<ProfitRulePO> query = new Query<ProfitRulePO>().eq("tenant_id", spTenantId);
        if (spNo != null && !spNo.isBlank()) {
            query.eq("sp_no", spNo);
        }
        return profitRuleRepository.selectList(query.orderByAsc("level")).stream()
                .map(this::toProfitView).toList();
    }

    /**
     * 分润规则保存（§5.7.4）。
     *
     * <p>挂公司层（tenant + sp），不挂号源层；层级 1–3，第 4 级提交即拒绝；
     * 逐级递减且相等允许；合计不超过服务商应得由调用方在算金额时校验。</p>
     */
    @Override
    @Transactional
    public ProfitRuleView saveProfitRule(String spTenantId, String spNo, int level, String baseType,
                                         int rateBp, Integer capBp, LocalDateTime effectiveFrom,
                                         String operator) {
        if (isBlank(spTenantId) || isBlank(spNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "服务商与租户不能为空");
        }
        if (level < 1 || level > 3) {
            // 第 4 级提交即拒绝，不提供"只读展示"后门（§5.7.4）
            throw new BizException(CommonErrorCode.PARAM_MISSING, "分润层级只能是 1–3 级");
        }
        if (rateBp < 0 || rateBp > 10_000) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "分润比例超出 0–10000bp");
        }
        String normalizedBase = (baseType == null || baseType.isBlank())
                ? "GROSS" : baseType.trim().toUpperCase(Locale.ROOT);
        if (!List.of("GROSS", "FEE_NET").contains(normalizedBase)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "计费基数只能是 GROSS / FEE_NET");
        }
        assertProfitChainNotInverted(spTenantId, spNo, level, rateBp);
        ProfitRulePO po = new ProfitRulePO();
        LocalDateTime now = LocalDateTime.now();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        po.createdBy = blankToDefault(operator, "system");
        po.ruleNo = "PR" + System.currentTimeMillis();
        po.tenantId = spTenantId;
        po.spNo = spNo;
        po.level = level;
        po.baseType = normalizedBase;
        po.rateBp = rateBp;
        po.capBp = capBp;
        po.ruleVersion = "PV" + System.currentTimeMillis();
        po.effectiveFrom = effectiveFrom == null ? now : effectiveFrom;
        po.status = EFFECTIVE;
        profitRuleRepository.insert(po);
        return toProfitView(po);
    }

    /** 逐级递减：下级不得高于上级；相等允许（§5.7.4）。 */
    private void assertProfitChainNotInverted(String tenantId, String spNo, int level, int rateBp) {
        List<ProfitRulePO> rules = profitRuleRepository.selectList(new Query<ProfitRulePO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).eq("status", EFFECTIVE));
        for (ProfitRulePO rule : rules) {
            if (rule.level == null) {
                continue;
            }
            if (rule.level < level && rule.rateBp != null && rateBp > rule.rateBp) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "下级分润比例不得高于上级：第 " + level + " 级 " + rateBp
                                + "bp > 第 " + rule.level + " 级 " + rule.rateBp + "bp");
            }
            if (rule.level > level && rule.rateBp != null && rateBp < rule.rateBp) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "上级分润比例不得低于下级：第 " + level + " 级 " + rateBp
                                + "bp < 第 " + rule.level + " 级 " + rule.rateBp + "bp");
            }
        }
    }

    private record RateContext(int costBp, int platformRetainBp, int contractCapBp) {
    }

    /** 按商户反查服务商，再取成本/平台留存/合同上限。 */
    private RateContext rateContext(String tenantId, String mchNo) {
        if (mchProfileRepository == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "商户档案不可用");
        }
        com.pay.milipay.merchant.repository.model.MchProfilePO mch =
                mchProfileRepository.selectOne(new Query<com.pay.milipay.merchant.repository.model.MchProfilePO>()
                        .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        if (mch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在");
        }
        return rateContextForSp(mch.spNo);
    }

    /** 服务商成本/平台留存/合同上限；任一缺失即拒绝，不默认放行。 */
    private RateContext rateContextForSp(String spNo) {
        if (isBlank(spNo) || "0".equals(spNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "直连商户不适用服务商合同费率边界");
        }
        com.pay.milipay.contracts.channel.ChannelQueryApi channelQuery =
                channelQueryApiProvider == null ? null : channelQueryApiProvider.getIfAvailable();
        if (channelQuery == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "号源成本查询不可用");
        }
        int costBp = channelQuery.lowestCostBp(spNo)
                .orElseThrow(() -> new BizException(CommonErrorCode.PARAM_MISSING,
                        "该服务商没有可用的号源成本费率"));
        com.pay.milipay.contracts.config.PlatformConfigApi config =
                platformConfigApiProvider == null ? null : platformConfigApiProvider.getIfAvailable();
        if (config == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "平台配置不可用");
        }
        int platformRetainBp = (int) config.valueAsLong("rate.platform_retain_bp", spNo)
                .orElseThrow(() -> new BizException(CommonErrorCode.PARAM_MISSING,
                        "未配置 rate.platform_retain_bp"));
        com.pay.milipay.merchant.repository.model.SpContractPO contract =
                spContractRepository == null ? null : spContractRepository.selectOne(
                        new Query<com.pay.milipay.merchant.repository.model.SpContractPO>()
                                .eq("tenant_id", spNo).eq("sp_no", spNo)
                                .orderByDesc("id").last("LIMIT 1"));
        if (contract == null || contract.maxRateBp == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "服务商合同未录最高商户费率 max_rate_bp，请先补录");
        }
        return new RateContext(costBp, platformRetainBp, contract.maxRateBp);
    }

    /** F06：审批/生效前按保存的成本快照复核；快照缺失即拒绝。 */
    private void requireSnapshots(RateVersionPO po) {
        if (po.costBpSnapshot == null || po.spProfitBpSnapshot == null
                || po.platformRetainBpSnapshot == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "费率版本缺少成本快照，请重新保存");
        }
        RateContext context = rateContext(po.tenantId, po.mchNo);
        RateIdentityValidator.require(new RateIdentityValidator.Check(po.rateBp,
                po.costBpSnapshot, po.spProfitBpSnapshot, po.platformRetainBpSnapshot,
                context.contractCapBp()));
    }

    private void assertNoPendingVersion(String tenantId, String mchNo, String excludeVersionNo) {
        for (RateVersionPO po : rateRepository.selectList(new Query<RateVersionPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .in("status", List.of(PENDING, EFFECTIVE)))) {
            if (excludeVersionNo != null && excludeVersionNo.equals(po.versionNo)) {
                continue;
            }
            if (PENDING.equals(po.status)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "存在待生效版本（生效时间 " + po.effectiveFrom + "），请先撤回或等生效");
            }
        }
    }

    private RateVersionPO requireVersion(String tenantId, String mchNo, String versionNo) {
        RateVersionPO po = rateRepository.selectOne(new Query<RateVersionPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).eq("version_no", versionNo)
                .last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "费率版本不存在");
        }
        return po;
    }

    private String nextVersionNo(String tenantId, String mchNo) {
        int max = 0;
        for (RateVersionPO po : rateRepository.selectList(new Query<RateVersionPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo))) {
            String versionNo = po.versionNo;
            if (versionNo != null && versionNo.startsWith("RV")) {
                try {
                    max = Math.max(max, Integer.parseInt(versionNo.substring(2)));
                } catch (NumberFormatException ignore) {
                    // 非标准版本号不参与自增
                }
            }
        }
        return String.format("RV%04d", max + 1);
    }

    private int currentRateBp(String tenantId, String mchNo) {
        return Optional.ofNullable(rateRepository.selectOne(new Query<RateVersionPO>()
                        .eq("tenant_id", tenantId).eq("mch_no", mchNo).eq("status", EFFECTIVE)
                        .orderByDesc("effective_from").last("LIMIT 1")))
                .map(po -> po.rateBp == null ? 0 : po.rateBp)
                .orElse(0);
    }

    private RateView toView(RateVersionPO po) {
        return new RateView(po.versionNo, po.tenantId, po.mchNo,
                po.rateBp == null ? 0 : po.rateBp,
                po.fixedFee == null ? 0L : po.fixedFee, po.capFee, po.effectiveFrom, po.status,
                po.confirmDocRef, po.approvedBy);
    }

    private ProfitRuleView toProfitView(ProfitRulePO po) {
        return new ProfitRuleView(po.ruleNo, po.spNo, po.level == null ? 0 : po.level, po.baseType,
                po.rateBp == null ? 0 : po.rateBp, po.capBp, po.ruleVersion, po.effectiveFrom,
                po.status);
    }

    // =====================================================================
    // §5.7 前端契约扩展实现
    // =====================================================================

    @Override
    public List<RateVersionItem> listVersionItems(String status, String keyword, String targetType) {
        // 费率版本表当前只承载商户费率；其它 target_type 不伪造数据。
        if (targetType != null && !targetType.isBlank() && !"MERCHANT".equalsIgnoreCase(targetType)) {
            return List.of();
        }
        Query<RateVersionPO> query = new Query<>();
        if (status != null && !status.isBlank()) {
            query.eq("status", toBackendStatus(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            query.and(w -> w.like("mch_no", kw).or().like("version_no", kw));
        }
        List<RateVersionPO> rows = rateRepository.selectList(query.orderByDesc("id"));
        java.util.Map<String, Boolean> pendingCache = new java.util.HashMap<>();
        List<RateVersionItem> result = new ArrayList<>();
        for (RateVersionPO po : rows) {
            com.pay.milipay.merchant.repository.model.MchProfilePO mch =
                    mchProfileRepository == null ? null : mchProfileRepository.selectOne(
                            new Query<com.pay.milipay.merchant.repository.model.MchProfilePO>()
                                    .eq("tenant_id", po.tenantId).eq("mch_no", po.mchNo)
                                    .last("LIMIT 1"));
            String key = po.tenantId + ":" + po.mchNo;
            boolean hasPending = pendingCache.computeIfAbsent(key, k -> hasPending(po.tenantId, po.mchNo));
            String name = mch == null ? po.mchNo : mch.mchName;
            result.add(new RateVersionItem(po.versionNo, "MERCHANT", po.mchNo, name,
                    "商户", name, po.rateBp == null ? 0 : po.rateBp,
                    RateIdentityValidator.bpToPercent(po.rateBp == null ? 0 : po.rateBp),
                    toFrontendStatus(po.status), po.confirmDocRef, po.effectiveFrom, null,
                    po.createdBy, po.approvedBy, null, po.createdAt, hasPending));
        }
        return result;
    }

    @Override
    public List<MerchantRateItem> listMerchantRateItems(String keyword, String spNo) {
        if (mchProfileRepository == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "商户档案不可用");
        }
        Query<com.pay.milipay.merchant.repository.model.MchProfilePO> query =
                new Query<com.pay.milipay.merchant.repository.model.MchProfilePO>()
                        .ne("sp_no", "0");
        if (spNo != null && !spNo.isBlank()) {
            query.eq("sp_no", spNo);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            query.and(w -> w.like("mch_no", kw).or().like("mch_name", kw));
        }
        List<MerchantRateItem> result = new ArrayList<>();
        for (com.pay.milipay.merchant.repository.model.MchProfilePO mch
                : mchProfileRepository.selectList(query.orderByDesc("id"))) {
            com.pay.milipay.merchant.repository.model.RateVersionPO effective =
                    rateRepository.selectOne(new Query<RateVersionPO>()
                            .eq("tenant_id", mch.tenantId).eq("mch_no", mch.mchNo)
                            .eq("status", EFFECTIVE).orderByDesc("effective_from").last("LIMIT 1"));
            int cost = effective == null || effective.costBpSnapshot == null
                    ? 0 : effective.costBpSnapshot;
            int spProfit = effective == null || effective.spProfitBpSnapshot == null
                    ? 0 : effective.spProfitBpSnapshot;
            int keep = effective == null || effective.platformRetainBpSnapshot == null
                    ? 0 : effective.platformRetainBpSnapshot;
            int cap = 0;
            int minCost = cost;
            try {
                RateContext context = rateContext(mch.tenantId, mch.mchNo);
                cost = context.costBp();
                keep = context.platformRetainBp();
                cap = context.contractCapBp();
                minCost = context.costBp();
                if (effective != null) {
                    spProfit = effective.spProfitBpSnapshot == null
                            ? Math.max(0, (effective.rateBp == null ? 0 : effective.rateBp) - cost - keep)
                            : effective.spProfitBpSnapshot;
                }
            } catch (BizException ignore) {
                // 成本/合同未录时列表不整体失败：只回已知快照，自助区间按 0 展示并提示补录。
            }
            String spName = spName(mch.spNo);
            int rate = effective == null || effective.rateBp == null ? 0 : effective.rateBp;
            result.add(new MerchantRateItem(mch.mchNo, mch.mchName, mch.spNo, spName,
                    mch.channelCode, mch.sourceNo, rate, RateIdentityValidator.bpToPercent(rate),
                    cost, spProfit, keep,
                    effective == null ? null : effective.versionNo,
                    effective == null ? null : effective.effectiveFrom,
                    minCost + keep, cap, minCost, hasPending(mch.tenantId, mch.mchNo)));
        }
        return result;
    }

    @Override
    public List<SpProfitItem> listSpProfitItems(String keyword) {
        if (spProfileRepository == null) {
            return List.of();
        }
        Query<com.pay.milipay.merchant.repository.model.SpProfilePO> query =
                new Query<com.pay.milipay.merchant.repository.model.SpProfilePO>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            query.and(w -> w.like("sp_no", kw).or().like("sp_name", kw));
        }
        List<SpProfitItem> result = new ArrayList<>();
        for (com.pay.milipay.merchant.repository.model.SpProfilePO sp
                : spProfileRepository.selectList(query.orderByAsc("sp_no"))) {
            com.pay.milipay.merchant.repository.model.ProfitRulePO rule = latestProfitRule(
                    sp.tenantId == null ? sp.spNo : sp.tenantId, sp.spNo, 1);
            int bp = rule == null || rule.rateBp == null ? 0 : rule.rateBp;
            String contractNo = null;
            if (spContractRepository != null) {
                com.pay.milipay.merchant.repository.model.SpContractPO contract =
                        spContractRepository.selectOne(
                                new Query<com.pay.milipay.merchant.repository.model.SpContractPO>()
                                        .eq("tenant_id", sp.tenantId == null ? sp.spNo : sp.tenantId)
                                        .eq("sp_no", sp.spNo).orderByDesc("id").last("LIMIT 1"));
                contractNo = contract == null ? null : contract.contractNo;
            }
            result.add(new SpProfitItem(sp.spNo, sp.spName, bp,
                    RateIdentityValidator.bpToPercent(bp),
                    rule == null ? null : rule.ruleVersion,
                    rule == null ? null : rule.effectiveFrom, contractNo,
                    allocatedBp(sp.tenantId == null ? sp.spNo : sp.tenantId, sp.spNo)));
        }
        return result;
    }

    @Override
    public List<AgentProfitItem> listAgentProfitItems(String spNo) {
        if (agentProfitRuleRepository == null) {
            return List.of();
        }
        Query<com.pay.milipay.merchant.repository.model.AgentProfitRulePO> query =
                new Query<com.pay.milipay.merchant.repository.model.AgentProfitRulePO>()
                        .eq("status", EFFECTIVE);
        if (spNo != null && !spNo.isBlank()) {
            query.eq("sp_no", spNo);
        }
        return agentProfitRuleRepository.selectList(query.orderByAsc("level").orderByAsc("agent_no"))
                .stream().map(po -> new AgentProfitItem(po.agentNo, po.agentName, po.spNo,
                        po.level == null ? 0 : po.level, po.profitBp == null ? 0 : po.profitBp,
                        RateIdentityValidator.bpToPercent(po.profitBp == null ? 0 : po.profitBp),
                        po.parentAgentNo, po.kind == null ? "AGENT" : po.kind, po.rewardRule))
                .toList();
    }

    @Override
    @Transactional
    public RateSubmitView saveContract(ContractSaveCommand command) {
        if (command == null || isBlank(command.targetType()) || isBlank(command.targetNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "target_type 与 target_no 必填");
        }
        String targetType = command.targetType().trim().toUpperCase(Locale.ROOT);
        if ("MERCHANT".equals(targetType)) {
            return saveMerchantContract(command);
        }
        if ("SP_PROFIT".equals(targetType)) {
            return saveSpProfitContract(command);
        }
        throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                "通道成本仅平台按号源维护，需渠道域成本版本接口接线后再开放");
    }

    private RateSubmitView saveMerchantContract(ContractSaveCommand command) {
        com.pay.milipay.merchant.repository.model.MchProfilePO mch =
                mchProfileRepository == null ? null : mchProfileRepository.selectOne(
                        new Query<com.pay.milipay.merchant.repository.model.MchProfilePO>()
                                .eq("mch_no", command.targetNo()).orderByDesc("id").last("LIMIT 1"));
        if (mch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在: " + command.targetNo());
        }
        // §5.7.6：紧急调价立即生效必须双人确认且记录原因；缺一拒绝，不静默降级为次日生效。
        boolean immediate = "IMMEDIATE".equalsIgnoreCase(command.effectiveTime());
        if (immediate) {
            if (isBlank(command.urgentReason())) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "紧急调价必须填写原因");
            }
            if (isBlank(command.confirmBy()) || isBlank(command.secondConfirmBy())
                    || command.confirmBy().equals(command.secondConfirmBy())) {
                throw new BizException(CommonErrorCode.NO_PERMISSION,
                        "紧急调价立即生效须双人确认（两个不同账号），缺少确认人不允许立即生效");
            }
        }
        LocalDateTime effectiveFrom = immediate ? LocalDateTime.now()
                : LocalDateTime.now().toLocalDate().plusDays(1).atStartOfDay();
        // 商户费率必须有生效的费率确认书，否则提交即拦截（§6.6 费率行）。
        if (isBlank(command.basisNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "商户费率必须填写费率确认书编号 basis_no，否则调价单提交即拦截");
        }
        RateView draft = save(new SaveCommand(mch.tenantId, mch.mchNo, command.targetRateBp(),
                0L, null, effectiveFrom, command.basisNo(), null, command.operator()));
        if (!immediate) {
            return new RateSubmitView(draft.versionNo(), toFrontendStatus(draft.status()),
                    "AP" + draft.versionNo(),
                    "已提交审批；审批通过只代表允许执行，还需执行一次「生效」",
                    draft.effectiveFrom());
        }
        RateView approved = approve(mch.tenantId, mch.mchNo, draft.versionNo(),
                command.confirmBy());
        RateView effected = effect(mch.tenantId, mch.mchNo, approved.versionNo(), null);
        opLog(mch.tenantId, "RATE_URGENT_EFFECT", mch.tenantId + ":" + mch.mchNo + ":"
                + effected.versionNo() + ":" + command.confirmBy() + "/" + command.secondConfirmBy()
                + ":" + command.urgentReason());
        return new RateSubmitView(effected.versionNo(), toFrontendStatus(effected.status()),
                "AP" + effected.versionNo(),
                "紧急调价已双人确认并立即生效，原因：" + command.urgentReason(),
                effected.effectiveFrom());
    }

    private RateSubmitView saveSpProfitContract(ContractSaveCommand command) {
        com.pay.milipay.merchant.repository.model.SpProfilePO sp = spProfileRepository == null
                ? null : spProfileRepository.selectOne(
                        new Query<com.pay.milipay.merchant.repository.model.SpProfilePO>()
                                .eq("sp_no", command.targetNo()).last("LIMIT 1"));
        if (sp == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "服务商不存在");
        }
        if (isBlank(command.basisNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "服务商分润必须填写合同编号 basis_no");
        }
        ProfitRuleView rule = saveProfitRule(sp.tenantId == null ? sp.spNo : sp.tenantId,
                sp.spNo, 1, "GROSS", command.targetRateBp(), null,
                command.effectiveTime() == null ? null : LocalDateTime.now(), command.operator());
        return new RateSubmitView(rule.ruleVersion(), "EFFECTIVE", "AP" + rule.ruleVersion(),
                "服务商分润已按合同保存；订单按下单时刻快照计费", rule.effectiveFrom());
    }

    @Override
    @Transactional
    public AgentProfitSaveView saveAgentProfitChain(AgentProfitSaveCommand command) {
        if (command == null || isBlank(command.spNo()) || command.rules() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "服务商与分润链必填");
        }
        if (agentProfitRuleRepository == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "代理分润台账未装配");
        }
        com.pay.milipay.merchant.repository.model.SpProfilePO sp = spProfileRepository == null
                ? null : spProfileRepository.selectOne(
                        new Query<com.pay.milipay.merchant.repository.model.SpProfilePO>()
                                .eq("sp_no", command.spNo()).last("LIMIT 1"));
        String spTenantId = sp == null || sp.tenantId == null ? command.spNo() : sp.tenantId;
        com.pay.milipay.merchant.repository.model.ProfitRulePO spRule =
                latestProfitRule(spTenantId, command.spNo(), 1);
        if (spRule == null || spRule.rateBp == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "服务商应得分润未配置（profit_rule level=1），不能分配下级");
        }
        int spProfit = spRule.rateBp;
        // 代理关系用于取层级与上级：请求只带 agent_no + profit_bp，层级不信任前端。
        java.util.Map<String, com.pay.milipay.merchant.repository.model.AgentRelationPO> relations =
                new java.util.HashMap<>();
        if (agentRelationRepository != null) {
            for (com.pay.milipay.merchant.repository.model.AgentRelationPO relation
                    : agentRelationRepository.selectList(
                            new Query<com.pay.milipay.merchant.repository.model.AgentRelationPO>()
                                    .eq("tenant_id", spTenantId).eq("sp_no", command.spNo())
                                    .eq("status", "ACTIVE"))) {
                if (relation.childNo != null) {
                    relations.put(relation.childNo, relation);
                }
            }
        }
        java.util.Map<String, Integer> inputBp = new java.util.HashMap<>();
        for (AgentProfitInput input : command.rules()) {
            if (input != null && input.agentNo() != null) {
                inputBp.put(input.agentNo(), input.profitBp());
            }
        }
        int allocated = 0;
        for (AgentProfitInput input : command.rules()) {
            if (input == null || isBlank(input.agentNo())) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "代理编号不能为空");
            }
            if (input.profitBp() < 0) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "分润比例不能为负");
            }
            com.pay.milipay.merchant.repository.model.AgentRelationPO relation =
                    relations.get(input.agentNo());
            if (relation == null) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "代理关系不存在或未生效: " + input.agentNo());
            }
            int level = relation.level == null ? 0 : relation.level;
            if (level < 2 || level > 3) {
                // 第 4 级提交即拒绝，不提供只读后门（§5.7.4）
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "代理层级只能是 2–3 级，第 4 级提交即拒绝: " + input.agentNo());
            }
            Integer parentBp = inputBp.get(relation.parentNo);
            if (relation.parentNo == null || relation.parentNo.isBlank()
                    || relation.parentNo.equals(command.spNo())) {
                parentBp = spProfit;
            }
            if (parentBp != null && input.profitBp() > parentBp) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "下级分润不得高于上级：代理 " + input.agentNo() + " 设 "
                                + RateIdentityValidator.bpToPercent(input.profitBp())
                                + "，最大可设 " + RateIdentityValidator.bpToPercent(parentBp)
                                + "（相等允许、倒挂拒绝）");
            }
            allocated += input.profitBp();
        }
        if (allocated > spProfit) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "各级合计 " + RateIdentityValidator.bpToPercent(allocated)
                            + " 超过服务商应得 " + RateIdentityValidator.bpToPercent(spProfit)
                            + "，超出即拒绝保存；最大可设 "
                            + RateIdentityValidator.bpToPercent(spProfit));
        }
        // 新版本生效，旧版本置 EXPIRED 保留（版本链只增不改）
        for (com.pay.milipay.merchant.repository.model.AgentProfitRulePO old
                : agentProfitRuleRepository.selectList(
                        new Query<com.pay.milipay.merchant.repository.model.AgentProfitRulePO>()
                                .eq("tenant_id", spTenantId).eq("sp_no", command.spNo())
                                .eq("status", EFFECTIVE))) {
            old.status = EXPIRED;
            old.updatedAt = LocalDateTime.now();
            agentProfitRuleRepository.updateById(old);
        }
        LocalDateTime now = LocalDateTime.now();
        String batchVersion = "APV" + System.currentTimeMillis();
        for (AgentProfitInput input : command.rules()) {
            com.pay.milipay.merchant.repository.model.AgentRelationPO relation =
                    relations.get(input.agentNo());
            com.pay.milipay.merchant.repository.model.AgentProfitRulePO po =
                    new com.pay.milipay.merchant.repository.model.AgentProfitRulePO();
            po.version = 0;
            po.createdAt = now;
            po.updatedAt = now;
            po.createdBy = blankToDefault(command.operator(), "system");
            po.tenantId = spTenantId;
            po.spNo = command.spNo();
            po.agentNo = input.agentNo();
            po.agentName = relation == null ? null : relation.childNo;
            po.level = relation == null ? null : relation.level;
            po.parentAgentNo = relation == null ? null : relation.parentNo;
            po.kind = "AGENT";
            po.profitBp = input.profitBp();
            po.ruleVersion = batchVersion;
            po.effectiveFrom = now;
            po.status = EFFECTIVE;
            agentProfitRuleRepository.insert(po);
        }
        opLog(spTenantId, "AGENT_PROFIT_SAVE", command.spNo() + ":" + batchVersion);
        return new AgentProfitSaveView(true, allocated, spProfit - allocated);
    }

    @Override
    @Transactional
    public RateSubmitView effectByVersionNo(String versionNo, String operator) {
        RateVersionPO po = requireVersionByNo(versionNo);
        RateView view = effect(po.tenantId, po.mchNo, po.versionNo, null);
        return new RateSubmitView(view.versionNo(), toFrontendStatus(view.status()),
                "AP" + view.versionNo(), "版本已生效，新订单按新费率快照计算",
                view.effectiveFrom());
    }

    @Override
    @Transactional
    public RateRollbackView rollbackByVersionNo(String versionNo, String reason, String operator) {
        if (isBlank(reason)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "回滚必须填写原因");
        }
        RateVersionPO po = requireVersionByNo(versionNo);
        RateView view = rollback(po.tenantId, po.mchNo, po.versionNo, operator, reason);
        return new RateRollbackView(view.versionNo(), versionNo, toFrontendStatus(view.status()));
    }

    @Override
    @Transactional
    public RateView reject(String versionNo, String reason, String operator) {
        if (isBlank(reason)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "驳回必须填写理由");
        }
        RateVersionPO po = requireVersionByNo(versionNo);
        // 审批中（PENDING）才可驳回；已生效/已失效不回退，避免篡改历史。
        if (!PENDING.equals(po.status) && !DRAFT.equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有审批中/草稿版本可驳回，当前: " + po.status);
        }
        po.status = REJECTED;
        po.updatedAt = LocalDateTime.now();
        po.updatedBy = blankToDefault(operator, "system");
        po.version = po.version == null ? 1 : po.version + 1;
        rateRepository.updateById(po);
        opLog(po.tenantId, "RATE_REJECT", po.tenantId + ":" + po.mchNo + ":" + versionNo
                + ":" + reason);
        return toView(po);
    }

    @Override
    @Transactional
    public RateBatchView batchByScope(String scope, String scopeValue, int targetRateBp,
                                      String basisNo, String operator) {
        if (isBlank(scope) || isBlank(scopeValue)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "批量范围与范围值必填");
        }
        if (mchProfileRepository == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "商户档案不可用");
        }
        Query<com.pay.milipay.merchant.repository.model.MchProfilePO> query =
                new Query<com.pay.milipay.merchant.repository.model.MchProfilePO>()
                        .ne("sp_no", "0");
        if ("SP_ALL".equalsIgnoreCase(scope)) {
            query.eq("sp_no", scopeValue);
        } else if ("CATEGORY_ALL".equalsIgnoreCase(scope)) {
            query.eq("category_code", scopeValue);
        } else {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "批量范围只能是 SP_ALL / CATEGORY_ALL");
        }
        List<com.pay.milipay.merchant.repository.model.MchProfilePO> targets =
                mchProfileRepository.selectList(query.orderByAsc("id"));
        List<BatchRejection> rejected = new ArrayList<>();
        // 先全量校验，任一失败整单拒绝，不落任何一行（§5.7.6）。
        for (com.pay.milipay.merchant.repository.model.MchProfilePO mch : targets) {
            try {
                assertNoPendingVersion(mch.tenantId, mch.mchNo, null);
                RateContext context = rateContext(mch.tenantId, mch.mchNo);
                int spProfit = targetRateBp - context.costBp() - context.platformRetainBp();
                RateIdentityValidator.require(new RateIdentityValidator.Check(targetRateBp,
                        context.costBp(), spProfit, context.platformRetainBp(),
                        context.contractCapBp()));
            } catch (BizException e) {
                rejected.add(new BatchRejection(mch.mchNo, e.getMessage()));
            }
        }
        String approvalNo = "BA" + System.currentTimeMillis();
        if (!rejected.isEmpty()) {
            opLog(null, "RATE_BATCH_REJECTED", approvalNo + ":" + rejected.size());
            return new RateBatchView(approvalNo, targets.size(), 0, List.copyOf(rejected), true);
        }
        for (com.pay.milipay.merchant.repository.model.MchProfilePO mch : targets) {
            save(new SaveCommand(mch.tenantId, mch.mchNo, targetRateBp, 0L, null,
                    LocalDateTime.now().toLocalDate().plusDays(1).atStartOfDay(), basisNo,
                    null, operator));
        }
        opLog(null, "RATE_BATCH_SAVED", approvalNo + ":" + targets.size());
        return new RateBatchView(approvalNo, targets.size(), targets.size(), List.of(), true);
    }

    private RateVersionPO requireVersionByNo(String versionNo) {
        if (isBlank(versionNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "version_no 必填");
        }
        RateVersionPO po = rateRepository.selectOne(new Query<RateVersionPO>()
                .eq("version_no", versionNo).orderByDesc("id").last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "费率版本不存在: " + versionNo);
        }
        return po;
    }

    private boolean hasPending(String tenantId, String mchNo) {
        return rateRepository.selectCount(new Query<RateVersionPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).eq("status", PENDING)) > 0;
    }

    private com.pay.milipay.merchant.repository.model.ProfitRulePO latestProfitRule(
            String tenantId, String spNo, int level) {
        return profitRuleRepository.selectOne(new Query<com.pay.milipay.merchant.repository.model.ProfitRulePO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).eq("level", level)
                .eq("status", EFFECTIVE).orderByDesc("id").last("LIMIT 1"));
    }

    private int allocatedBp(String tenantId, String spNo) {
        if (agentProfitRuleRepository == null) {
            return 0;
        }
        int sum = 0;
        for (com.pay.milipay.merchant.repository.model.AgentProfitRulePO po
                : agentProfitRuleRepository.selectList(
                        new Query<com.pay.milipay.merchant.repository.model.AgentProfitRulePO>()
                                .eq("tenant_id", tenantId).eq("sp_no", spNo).eq("status", EFFECTIVE))) {
            sum += po.profitBp == null ? 0 : po.profitBp;
        }
        return sum;
    }

    private String spName(String spNo) {
        if (spProfileRepository == null || isBlank(spNo) || "0".equals(spNo)) {
            return null;
        }
        com.pay.milipay.merchant.repository.model.SpProfilePO sp = spProfileRepository.selectOne(
                new Query<com.pay.milipay.merchant.repository.model.SpProfilePO>()
                        .eq("sp_no", spNo).last("LIMIT 1"));
        return sp == null ? null : sp.spName;
    }

    /** 前端状态 ↔ 后端状态映射；未知值原样返回，便于暴露非法筛选而不是静默取全量。 */
    private static String toBackendStatus(String status) {
        return switch (status.trim().toUpperCase(Locale.ROOT)) {
            case "APPROVING", "PENDING_EFFECT" -> PENDING;
            case "VALID" -> EFFECTIVE;
            default -> status.trim().toUpperCase(Locale.ROOT);
        };
    }

    private static String toFrontendStatus(String status) {
        if (PENDING.equals(status)) {
            return "PENDING_EFFECT";
        }
        return status;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToDefault(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }
}
