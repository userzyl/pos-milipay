package com.pay.milipay.route.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.route.domain.allocation.SourceAllocationRules;
import com.pay.milipay.route.repository.Query;
import com.pay.milipay.route.repository.SourceAllocationRepository;
import com.pay.milipay.route.repository.SourceReservePoolRepository;
import com.pay.milipay.route.repository.model.SourceAllocationPO;
import com.pay.milipay.route.repository.model.SourceReservePoolPO;
import com.pay.milipay.route.service.SourceAllocationService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * §4.10.4（第 1081–1094 行）号源分配管理实现。
 *
 * <p>规则本体在 {@link SourceAllocationRules}（纯领域类，无框架依赖）；本类只负责
 * 取数、调用规则、落库与视图组装。</p>
 *
 * <p>在途校验走 {@code TradeQueryApi.countInFlight}；交易域未装配时<b>不静默放行</b>——
 * 回收额度前必须能证明没有在途，查不到就拒绝（第 1091 行是资金安全前置）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class SourceAllocationServiceImpl implements SourceAllocationService {

    private final SourceAllocationRepository allocationRepository;
    private final SourceReservePoolRepository poolRepository;

    /** §4.10.4 第 1091 行在途校验依赖；交易域不可用时拒绝回收。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.trade.TradeQueryApi tradeQueryApi;

    /** S02（grant 三项校验）：商户经营类目/归属解析依赖；商户域不可用时拒绝分配（fail-closed）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.merchant.MerchantQueryApi merchantQueryApi;

    /** S02（grant 三项校验）：类目字典/号源已开通场景/号源归属只读数据源。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.route.mapper.GrantValidationMapper grantValidationMapper;

    public SourceAllocationServiceImpl(SourceAllocationRepository allocationRepository,
                                       SourceReservePoolRepository poolRepository) {
        this.allocationRepository = allocationRepository;
        this.poolRepository = poolRepository;
    }

    @Override
    @Transactional
    public AllocationView grant(GrantCommand command) {
        if (command == null || command.sourceNo() == null || command.sourceNo().isBlank()
                || command.mchNo() == null || command.mchNo().isBlank()
                || command.tenantId() == null || command.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "分配必须指定号源、商户与租户归属（§4.10.4）");
        }
        SourceReservePoolPO pool = pool(command.sourceNo());
        // S02（grant 三项校验收口）：类目 ACTIVE、场景 ⊆ 号源已开通场景、号源归属一致。
        // 均为资金安全前置，任一数据源不可用即 fail-closed 拒绝，不静默放行。
        assertGrantEligibility(command);
        long alreadyAllocated = sumActiveAllocatedFen(command.sourceNo());
        // 第 1090 行：超额拒绝并展示"已分配 / 可分配 / 本次申请"三个数
        SourceAllocationRules.assertQuota(alreadyAllocated, pool.totalQuotaFen,
                pool.reserveRatioBp, command.requestedFen());
        // 第 1088 行：绑定前校验"商户限额 ≤ 号源剩余额度"（第四道限额，§4.6）。
        assertMerchantLimitEligible(command, pool, alreadyAllocated);
        // 第 1088 行：允许多绑，只防重复绑定同号源同场景
        SourceAllocationRules.assertMultipleBindingsAllowed(
                activeSourceNos(command.tenantId(), command.mchNo()), command.sourceNo());

        Query<SourceAllocationPO> existingQuery = new Query<SourceAllocationPO>()
                .eq("tenant_id", command.tenantId())
                .eq("source_no", command.sourceNo())
                .eq("mch_no", command.mchNo());
        if (command.scene() == null) {
            // scene 为 NULL = 该号源全部场景；用 isNull 才能命中，eq(col, null) 恒不匹配
            existingQuery.isNull("scene");
        } else {
            existingQuery.eq("scene", command.scene());
        }
        SourceAllocationPO existing = allocationRepository.selectOne(
                existingQuery.last("LIMIT 1"));
        LocalDateTime now = LocalDateTime.now();
        if (existing != null) {
            // 同键再次分配 = 追加额度（唯一键 uk_1 已在库上，不能插第二行）
            if ("REVOKED".equals(existing.status)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "该分配已回收，请新建分配而不是复用历史记录（§4.10.4 第 1083 行）");
            }
            // A-D-36 收口：三方一致（应用↔号源↔商户）。分配模型中"应用绑定"维度即既有分配
            // 记录（uk_1=tenant+mch+source+scene 兜底 appid↔sub_mchid 绑定，恒成立传 true）；
            // 号源/商户任一与既有记录不一致即拒绝——防止未来放宽取数条件造成错绑。
            com.pay.milipay.route.domain.allocation.SourceAllocationRules.assertTripleConsistent(
                    existing.sourceNo, command.sourceNo(), existing.mchNo, command.mchNo(), true);
            // A-D-35 收口：分配归属租户不可经 grant 直改（改归属走迁移/换绑流程，L1087）。
            com.pay.milipay.route.domain.allocation.SourceAllocationRules.assertOwnerChangeNotDirect(
                    existing.tenantId, command.tenantId());
            existing.allocatedFen = nz(existing.allocatedFen) + command.requestedFen();
            existing.updatedBy = command.operator();
            allocationRepository.updateById(existing);
            return view(existing, reuseHint(existing.sourceNo));
        }
        SourceAllocationPO po = new SourceAllocationPO();
        po.tenantId = command.tenantId();
        po.sourceNo = command.sourceNo();
        po.mchNo = command.mchNo();
        po.scene = command.scene();
        po.allocatedFen = command.requestedFen();
        po.usedFen = 0L;
        po.status = "ACTIVE";
        po.grantedBy = command.operator();
        po.grantedAt = now;
        po.createdBy = command.operator() == null ? "system" : command.operator();
        po.traceId = UUID.randomUUID().toString().replace("-", "");
        allocationRepository.insert(po);
        return view(po, reuseHint(po.sourceNo));
    }

    @Override
    @Transactional
    public AllocationView revoke(String sourceNo, String mchNo, String scene, String reason) {
        if (sourceNo == null || mchNo == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        Query<SourceAllocationPO> query = new Query<SourceAllocationPO>()
                .eq("source_no", sourceNo)
                .eq("mch_no", mchNo)
                .eq("status", "ACTIVE");
        if (scene != null) {
            query.eq("scene", scene);
        }
        SourceAllocationPO po = allocationRepository.selectOne(query.last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "未找到生效中的分配关系");
        }
        if (tradeQueryApi == null) {
            // 第 1091 行是资金安全前置：拿不到在途数据就不能证明可回收
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "交易域不可用，无法确认在途交易，拒绝回收额度（§4.10.4 第 1091 行）");
        }
        long inFlight = tradeQueryApi.countInFlight(po.tenantId, po.mchNo);
        // 在途笔数大于 0 即拒绝；金额按该分配的已用额度估算给出参考值
        SourceAllocationRules.assertRevocable(inFlight, nz(po.usedFen));

        po.status = "REVOKED";
        po.revokedAt = LocalDateTime.now();
        po.revokeReason = reason;
        allocationRepository.updateById(po);
        return view(po, reuseHint(po.sourceNo));
    }

    @Override
    public List<AllocationView> bySource(String sourceNo) {
        if (sourceNo == null || sourceNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String hint = reuseHint(sourceNo);
        return allocationRepository.selectList(new Query<SourceAllocationPO>()
                        .eq("source_no", sourceNo)
                        .orderByDesc("id"))
                .stream().map(po -> view(po, hint)).toList();
    }

    @Override
    public List<AllocationView> byMerchant(String tenantId, String mchNo) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        Query<SourceAllocationPO> query = new Query<SourceAllocationPO>().eq("tenant_id", tenantId);
        if (mchNo != null && !mchNo.isBlank()) {
            query.eq("mch_no", mchNo);
        }
        return allocationRepository.selectList(query.orderByDesc("id"))
                .stream().map(po -> view(po, reuseHint(po.sourceNo))).toList();
    }

    /**
     * P-SP-13：服务商名下号源与分配额度。
     *
     * <p>只读聚合：号源归属来自 source（按 owner_tenant_id 过滤），额度和商户数来自
     * source_allocation（仅 ACTIVE）。不返回成本、凭证、路由规则。</p>
     */
    @Override
    public List<PartnerSourceAllocationView> partnerView(String ownerTenantId) {
        if (ownerTenantId == null || ownerTenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (grantValidationMapper == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "号源数据源不可用，无法生成服务商号源分配视图");
        }
        List<com.pay.milipay.route.repository.model.PartnerSourceRow> rows =
                grantValidationMapper.selectPartnerSources(ownerTenantId);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<PartnerSourceAllocationView> views = new java.util.ArrayList<>();
        for (com.pay.milipay.route.repository.model.PartnerSourceRow row : rows) {
            List<SourceAllocationPO> allocations = allocationRepository.selectList(
                    new Query<SourceAllocationPO>().eq("source_no", row.sourceNo)
                            .eq("status", "ACTIVE"));
            long allocated = 0L;
            long used = 0L;
            java.util.Set<String> merchants = new java.util.HashSet<>();
            for (SourceAllocationPO allocation : allocations) {
                allocated += nz(allocation.allocatedFen);
                used += nz(allocation.usedFen);
                if (allocation.mchNo != null) {
                    merchants.add(allocation.mchNo);
                }
            }
            SourceReservePoolPO pool = pool(row.sourceNo);
            long allocatable = SourceAllocationRules.allocatableFen(pool.totalQuotaFen,
                    pool.reserveRatioBp);
            long remaining = Math.max(0L, allocatable - allocated);
            views.add(new PartnerSourceAllocationView(row.sourceNo, row.sourceName,
                    row.channelCode, row.status, allocated, used, merchants.size(), remaining));
        }
        return views;
    }

    @Override
    public QuotaView quota(String sourceNo) {
        SourceReservePoolPO pool = pool(sourceNo);
        long allocatable = SourceAllocationRules.allocatableFen(pool.totalQuotaFen,
                pool.reserveRatioBp);
        long allocated = sumActiveAllocatedFen(sourceNo);
        return new QuotaView(sourceNo, pool.totalQuotaFen,
                SourceAllocationRules.validRatioBp(pool.reserveRatioBp),
                allocatable, allocated, Math.max(0L, allocatable - allocated));
    }

    @Override
    @Transactional
    public QuotaView saveQuota(String sourceNo, long totalQuotaFen, Integer reserveRatioBp) {
        if (sourceNo == null || sourceNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (totalQuotaFen <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID, "号源总额度必须大于 0");
        }
        SourceReservePoolPO pool = poolRepository.selectOne(new Query<SourceReservePoolPO>()
                .eq("source_no", sourceNo).last("LIMIT 1"));
        int ratio = SourceAllocationRules.validRatioBp(reserveRatioBp);
        if (pool == null) {
            pool = new SourceReservePoolPO();
            pool.sourceNo = sourceNo;
            pool.totalQuotaFen = totalQuotaFen;
            pool.reserveRatioBp = ratio;
            pool.createdBy = "system";
            poolRepository.insert(pool);
        } else {
            // 缩小总额度不能把已有分配挤成负数：先校验新可分配额仍覆盖已分配
            long allocatable = SourceAllocationRules.allocatableFen(totalQuotaFen, ratio);
            long allocated = sumActiveAllocatedFen(sourceNo);
            if (allocated > allocatable) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "新额度不足：已分配 " + allocated + " 分，新可分配 " + allocatable
                                + " 分（§4.10.4 第 1090 行）");
            }
            pool.totalQuotaFen = totalQuotaFen;
            pool.reserveRatioBp = ratio;
            poolRepository.updateById(pool);
        }
        return quota(sourceNo);
    }

    /**
     * S02（grant 三项校验收口，§4.10.4 / A-D-35/36）：
     * <ol>
     *   <li><b>类目校验</b>：商户经营类目必须在类目字典存在、非禁入且 ACTIVE
     *       （口径同进件侧 {@code CategoryPolicy.assertUsable}；类目取自商户域快照）；</li>
     *   <li><b>场景校验</b>：指定场景必须 ⊆ 号源已开通场景（{@code source_scene.opened=1}，
     *       即渠道场景/能力矩阵口径；scene 为空 = 不限场景，运行时场景闸兜底）；</li>
     *   <li><b>归属校验</b>：号源当前归属必须与按商户解析出的归属一致
     *       （M-01 口径：间连取 sp_no，直连回退租户自身），不一致即试图改归属，
     *       {@link com.pay.milipay.route.domain.allocation.SourceAllocationRules
     *       #assertOwnerChangeNotDirect} 拒绝并指向迁移/换绑流程（L1087）。</li>
     * </ol>
     * 数据源不可用（校验 mapper / 商户域契约未装配、号源或商户查不到）一律 fail-closed 拒绝。
     */
    private void assertGrantEligibility(com.pay.milipay.route.service.SourceAllocationService.GrantCommand command) {
        if (grantValidationMapper == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "号源/类目/场景校验数据源不可用，拒绝分配（fail-closed，§4.10.4）");
        }
        String owner = grantValidationMapper.selectSourceOwner(command.sourceNo());
        if (owner == null || owner.isBlank()) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND,
                    "号源不存在或未登记: " + command.sourceNo());
        }
        if (command.scene() != null && !command.scene().isBlank()) {
            java.util.List<String> opened =
                    grantValidationMapper.selectOpenedScenes(command.sourceNo());
            if (opened == null || !opened.contains(command.scene())) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "场景未在该号源开通: " + command.scene() + "（§4.10.4，场景必须 ⊆ 号源已开通场景）");
            }
        }
        if (merchantQueryApi == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "商户域不可用，无法完成类目/归属三方校验，拒绝分配（fail-closed）");
        }
        com.pay.milipay.contracts.merchant.MerchantQueryApi.MerchantSnapshot mch =
                merchantQueryApi.find(command.tenantId(), command.mchNo()).orElse(null);
        if (mch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND,
                    "商户不存在: " + command.mchNo() + "，无法完成三方一致校验（§4.10.4 第 1089 行）");
        }
        com.pay.milipay.route.repository.model.CategoryPO category =
                grantValidationMapper.selectCategory(mch.categoryCode());
        if (category == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "类目不存在或未登记: " + mch.categoryCode());
        }
        if (category.forbidden != null && category.forbidden == 1) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "禁入类目，禁止分配: " + mch.categoryCode());
        }
        if (!"ACTIVE".equals(category.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "类目未启用: " + mch.categoryCode());
        }
        // L1087 收口：归属不一致 = 经分配通道改号源归属，拒绝并指向迁移/换绑流程
        String resolvedOwner = mch.spNo() != null && !mch.spNo().isBlank() && !"0".equals(mch.spNo())
                ? mch.spNo() : command.tenantId();
        com.pay.milipay.route.domain.allocation.SourceAllocationRules
                .assertOwnerChangeNotDirect(owner, resolvedOwner);
    }

    /** 取机动池；未配置时按"总额度 0 + 出厂 10%"处理，不臆造额度。 */
    private SourceReservePoolPO pool(String sourceNo) {
        if (sourceNo == null || sourceNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SourceReservePoolPO pool = poolRepository.selectOne(new Query<SourceReservePoolPO>()
                .eq("source_no", sourceNo).last("LIMIT 1"));
        if (pool != null) {
            return pool;
        }
        SourceReservePoolPO empty = new SourceReservePoolPO();
        empty.sourceNo = sourceNo;
        empty.totalQuotaFen = 0L;
        empty.reserveRatioBp = SourceAllocationRules.DEFAULT_RESERVE_RATIO_BP;
        return empty;
    }

    /** 该号源所有生效分配的额度之和（第 1090 行的"已分配"）。 */
    private long sumActiveAllocatedFen(String sourceNo) {
        List<SourceAllocationPO> actives = allocationRepository
                .selectList(new Query<SourceAllocationPO>()
                        .eq("source_no", sourceNo).eq("status", "ACTIVE"));
        long sum = 0L;
        for (SourceAllocationPO po : actives) {
            sum += nz(po.allocatedFen);
        }
        return sum;
    }

    /** 该商户已绑定的生效号源（第 1088 行多绑校验）。 */
    private List<String> activeSourceNos(String tenantId, String mchNo) {
        return allocationRepository.selectList(new Query<SourceAllocationPO>()
                        .eq("tenant_id", tenantId).eq("mch_no", mchNo).eq("status", "ACTIVE"))
                .stream().map(po -> po.sourceNo).toList();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }

    /**
     * §4.10.4 绑定前校验：商户层限额 ≤ 号源剩余额度（第四道）。
     *
     * <p>商户域 {@link com.pay.milipay.contracts.merchant.MerchantQueryApi#limits} 返回空
     * 表示未配置/契约未落地；此时不臆造限额，记录 TODO 告警后继续——真正的超限仍由
     * 第 1090 行"商户额度之和 ≤ 号源额度 ×（1 − 机动比例）"兜底。</p>
     */
    private void assertMerchantLimitEligible(
            com.pay.milipay.route.service.SourceAllocationService.GrantCommand command,
            SourceReservePoolPO pool, long alreadyAllocated) {
        if (merchantQueryApi == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "商户域不可用，无法校验商户限额，拒绝分配（fail-closed，§4.6）");
        }
        java.util.Optional<com.pay.milipay.contracts.merchant.MerchantQueryApi.LimitSnapshot> limits =
                merchantQueryApi.limits(command.tenantId(), command.mchNo());
        if (limits == null || limits.isEmpty()) {
            // TODO §4.6 第四道：商户限额契约尚未返回数据，无法前置校验；超限仍由号源额度兜底。
            org.slf4j.LoggerFactory.getLogger(SourceAllocationServiceImpl.class)
                    .warn("op=ALLOCATION_MERCHANT_LIMIT_UNAVAILABLE tenant={} mch={} reason=CONTRACT_EMPTY",
                            command.tenantId(), command.mchNo());
            return;
        }
        long allocatable = SourceAllocationRules.allocatableFen(pool.totalQuotaFen,
                pool.reserveRatioBp);
        long remaining = Math.max(0L, allocatable - alreadyAllocated);
        com.pay.milipay.contracts.merchant.MerchantQueryApi.LimitSnapshot limit = limits.get();
        assertLimitNotAbove(limit.singleLimit(), remaining, "单笔");
        assertLimitNotAbove(limit.dailyLimit(), remaining, "日");
        assertLimitNotAbove(limit.monthlyLimit(), remaining, "月");
    }

    private static void assertLimitNotAbove(Long merchantLimit, long sourceRemaining,
                                            String label) {
        if (merchantLimit != null && merchantLimit > sourceRemaining) {
            throw new BizException(CommonErrorCode.MCH_LIMIT_EXCEEDED,
                    "商户" + label + "限额 " + merchantLimit + " 分 > 号源剩余额度 "
                            + sourceRemaining + " 分，拒绝绑定（§4.6 第四道）");
        }
    }

    /**
     * §4.10.4 冲突提示：目标服务商已有同渠道号源时返回"可复用/需新建"。
     * 只做提示，不自动合并——合并会悄悄改变额度归属。
     */
    private String reuseHint(String sourceNo) {
        if (grantValidationMapper == null || sourceNo == null || sourceNo.isBlank()) {
            return null;
        }
        String channel = grantValidationMapper.selectSourceChannel(sourceNo);
        String owner = grantValidationMapper.selectSourceOwner(sourceNo);
        if (channel == null || channel.isBlank() || owner == null || owner.isBlank()) {
            return null;
        }
        List<String> sameChannel = grantValidationMapper.selectSourceNosByOwnerAndChannel(owner, channel);
        List<String> others = sameChannel == null ? List.of()
                : sameChannel.stream().filter(no -> !sourceNo.equals(no)).toList();
        if (!others.isEmpty()) {
            return "可复用：" + owner + " 在同渠道已有号源 " + String.join(",", others)
                    + "；仅当额度/场景不满足时才需新建";
        }
        return "需新建：同渠道暂无其他号源，本号源为唯一归属";
    }

    private static AllocationView view(SourceAllocationPO po, String reuseHint) {
        return new AllocationView(po.sourceNo, po.mchNo, po.tenantId, po.scene,
                nz(po.allocatedFen), nz(po.usedFen), po.status, po.grantedBy,
                po.grantedAt, po.revokedAt, po.revokeReason, reuseHint);
    }
}
