package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.service.*;
import com.pay.milipay.channel.repository.model.ChannelCapabilityPO;
import com.pay.milipay.channel.repository.model.ChannelMaintainWindowPO;
import com.pay.milipay.channel.repository.model.ChannelPO;
import com.pay.milipay.channel.repository.model.CostVersionPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.repository.model.SourceScenePO;
import com.pay.milipay.channel.repository.ChannelCapabilityRepository;
import com.pay.milipay.channel.repository.ChannelMaintainWindowRepository;
import com.pay.milipay.channel.repository.ChannelRepository;
import com.pay.milipay.channel.repository.CostVersionRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.context.TenantPrincipal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 渠道只读契约实现，供 route/merchant 使用；不写交易表、不返回密钥/证书。
 * 成本与维护窗口的完整计算留给路由引擎，当前只返回基础快照。
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelQueryServiceImpl implements ChannelQueryService, ChannelQueryApi {

    private final ChannelRepository channelMapper;
    private final SourceRepository sourceMapper;
    private final SourceSceneRepository sceneMapper;
    private final ChannelCapabilityRepository capabilityMapper;
    private final CostVersionRepository costVersionMapper;
    private final ChannelMaintainWindowRepository maintainWindowMapper;
    private final CapacityReservationApiImpl capacityApi;
    private final CapacityReservationService reservationService;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    /** F06：按商户可用号源取最低成本；未装配时该方法返回 empty。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.route.SourceAllocationQueryApi sourceAllocationQueryApi;

    public ChannelQueryServiceImpl(ChannelRepository channelMapper, SourceRepository sourceMapper,
                               SourceSceneRepository sceneMapper,
                               ChannelCapabilityRepository capabilityMapper,
                               CostVersionRepository costVersionMapper,
                               ChannelMaintainWindowRepository maintainWindowMapper,
                               CapacityReservationApiImpl capacityApi,
                               CapacityReservationService reservationService,
                               com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        this.channelMapper = channelMapper;
        this.sourceMapper = sourceMapper;
        this.sceneMapper = sceneMapper;
        this.capabilityMapper = capabilityMapper;
        this.costVersionMapper = costVersionMapper;
        this.maintainWindowMapper = maintainWindowMapper;
        this.capacityApi = capacityApi;
        this.reservationService = reservationService;
        this.objectMapper = objectMapper;
    }

    /**
     * 候选号源不再按请求渠道过滤（F-10）：请求渠道只是提示，路由可选中其他渠道的号源。
     * 同时做 D-03 成本版本校验：无生效成本版本或成本为负的号源不进入候选。
     */
    @Override
    public List<SourceSnapshot> availableSources(String tenantId, String channelCode, String scene) {
        if (tenantId == null || tenantId.isBlank()) {
            // fail-closed：无归属租户不得退化为全量号源（B3B-P1-1）。
            throw new BizException(CommonErrorCode.PARAM_MISSING, "号源查询缺少租户归属");
        }
        Query<SourcePO> query = new Query<SourcePO>()
                .eq("owner_tenant_id", tenantId)
                // §4.10.3 批量摘路由：route_disabled=1 的号源不进候选集，但不必停用（保留追踪）。
                .eq("route_disabled", 0)
                .in("status", "EFFECTIVE", "WARNING");
        List<SourcePO> sources = sourceMapper.selectList(query);
        return sources.stream().map(source -> {
            if (!routable(source.channelCode)) {
                return null;
            }
            // §4.3：路由候选集只认 OPENED；APPLIED_PENDING_RECEIPT（opened=0）不得当作已开通。
            Set<String> scenes = sceneMapper.selectList(new Query<SourceScenePO>()
                            .eq("source_no", source.sourceNo).eq("opened", 1)
                            .eq("apply_status", "OPENED"))
                    .stream().map(s -> s.sceneCode).collect(Collectors.toSet());
            Set<String> capabilities = capabilities(source.channelCode);
            long costFen = currentCostFen(source.channelCode, source.sourceNo);
            if (costFen < 0) {
                return null;
            }
            return new SourceSnapshot(source.sourceNo, source.channelCode, source.ownerTenantId,
                    source.status, remainQuotaFen(source.sourceNo),
                    costFen, scenes, capabilities, source.healthScore == null ? 0 : source.healthScore);
        }).filter(java.util.Objects::nonNull)
                .filter(s -> scene == null || s.scenes().contains(scene)).toList();
    }

    /**
     * M01：剩余额度 = 当日有效限额 − 当日已用（全部商户合计）。
     * 未配置限额视为不限；Redis 不可用时 usedToday=0，返回限额本身，不让路由全灭。
     */
    private long remainQuotaFen(String sourceNo) {
        long limit = capacityApi.dailyLimit(sourceNo);
        if (limit == Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        long used = reservationService.usedToday(sourceNo);
        return Math.max(0L, limit - used);
    }

    /**
     * 当前生效成本（分）：无生效版本返回 -1（不可路由）；items_json 未约定 costFen 时返回 0，
     * 但版本存在性/生效性已校验（D-03 明示豁免“仅校验版本、不取金额”的项需在 24 登记）。
     */
    private long currentCostFen(String channelCode, String sourceNo) {
        Optional<CostVersionPO> version = currentCostVersion(channelCode, sourceNo);
        if (version.isEmpty()) {
            return -1L;
        }
        String json = version.get().itemsJson;
        if (json == null || json.isBlank()) {
            return 0L;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node = objectMapper.readTree(json);
            com.fasterxml.jackson.databind.JsonNode cost = node.has("costFen") ? node.get("costFen")
                    : node.get("cost_fen");
            return cost == null || !cost.isNumber() ? 0L : cost.asLong();
        } catch (Exception e) {
            // 成本 JSON 不可解析按不可路由处理，避免用 0 伪装通过。
            return -1L;
        }
    }

    @Override
    public Set<String> capabilities(String channelCode) {
        return capabilityMapper.selectList(new Query<ChannelCapabilityPO>()
                        .eq("channel_code", channelCode).eq("supported", 1))
                .stream().map(c -> c.sceneCode).collect(Collectors.toSet());
    }

    @Override
    public boolean routable(String channelCode) {
        ChannelPO channel = channelMapper.selectOne(new Query<ChannelPO>()
                .eq("channel_code", channelCode).last("LIMIT 1"));
        if (channel == null || !"ONLINE".equals(channel.status)) {
            return false;
        }
        // CHN-02：维护窗口内（未 ENDED 且当前时间落在窗口）渠道整体不可路由。
        LocalDateTime now = LocalDateTime.now();
        long activeWindows = maintainWindowMapper.selectCount(new Query<ChannelMaintainWindowPO>()
                .eq("channel_code", channelCode)
                .ne("status", "ENDED")
                .le("window_start", now)
                .ge("window_end", now));
        return activeWindows == 0;
    }

    @Override
    public boolean maintenanceActive(String channelCode) {
        if (channelCode == null || channelCode.isBlank()) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        return maintainWindowMapper.selectCount(new Query<ChannelMaintainWindowPO>()
                .eq("channel_code", channelCode)
                .ne("status", "ENDED")
                .le("window_start", now)
                .ge("window_end", now)) > 0;
    }

    @Override
    public Optional<CostSnapshot> currentCost(String channelCode, String sourceNo) {
        return currentCostVersion(channelCode, sourceNo).map(po ->
                new CostSnapshot(po.channelCode, po.sourceNo, po.versionNo,
                        po.ownerTenantId, po.effectiveFrom, costBp(po.itemsJson)));
    }

    @Override
    public java.util.OptionalInt lowestCostBp(String ownerTenantId) {
        if (ownerTenantId == null || ownerTenantId.isBlank()) {
            return java.util.OptionalInt.empty();
        }
        List<SourcePO> sources = sourceMapper.selectList(new Query<SourcePO>()
                .eq("owner_tenant_id", ownerTenantId)
                .in("status", "EFFECTIVE", "WARNING"));
        int min = Integer.MAX_VALUE;
        for (SourcePO source : sources) {
            Optional<CostVersionPO> version = currentCostVersion(source.channelCode, source.sourceNo);
            if (version.isEmpty()) {
                continue;
            }
            Integer bp = costBp(version.get().itemsJson);
            if (bp != null && bp >= 0) {
                min = Math.min(min, bp);
            }
        }
        return min == Integer.MAX_VALUE ? java.util.OptionalInt.empty()
                : java.util.OptionalInt.of(min);
    }

    @Override
    public java.util.OptionalInt lowestCostBpForMerchant(String mchNo, String ownerTenantId) {
        if (mchNo == null || mchNo.isBlank() || ownerTenantId == null
                || ownerTenantId.isBlank() || sourceAllocationQueryApi == null) {
            return java.util.OptionalInt.empty();
        }
        int min = Integer.MAX_VALUE;
        for (SourcePO source : sourceMapper.selectByOwnerTenant(ownerTenantId)) {
            boolean allocated = sourceAllocationQueryApi.activeBySource(source.sourceNo).stream()
                    .anyMatch(a -> mchNo.equals(a.mchNo()));
            if (!allocated) {
                continue;
            }
            Optional<CostVersionPO> version = currentCostVersion(source.channelCode, source.sourceNo);
            if (version.isEmpty()) {
                continue;
            }
            Integer bp = costBp(version.get().itemsJson);
            if (bp != null && bp >= 0) {
                min = Math.min(min, bp);
            }
        }
        return min == Integer.MAX_VALUE ? java.util.OptionalInt.empty()
                : java.util.OptionalInt.of(min);
    }

    /** F06：从 items_json 读取 cost_bp；缺键/非数字返回 null（调用方按不可用处理）。 */
    private Integer costBp(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node = objectMapper.readTree(json);
            com.fasterxml.jackson.databind.JsonNode bp = node.has("cost_bp")
                    ? node.get("cost_bp") : node.get("costBp");
            return bp == null || !bp.isNumber() ? null : bp.asInt();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * M08：按号源反查归属租户。
     *
     * <p>{@code source} 是 E 类资源表（只有 {@code owner_tenant_id} 没有 {@code tenant_id}），
     * 闸四对商户/服务商主体要求带 {@code owner_tenant_id} 谓词；而本查询的目的正是"不知道归属
     * 时反查归属"，无法预置谓词。因此只在这一条只读查询上临时使用受限平台主体，查完立即恢复，
     * 不改变调用方上下文，也不读取任何凭证字段。M04 的平台角色白名单落地后应改为显式豁免。</p>
     */
    @Override
    public Optional<String> ownerTenantOf(String sourceNo) {
        if (sourceNo == null || sourceNo.isBlank()) {
            return Optional.empty();
        }
        TenantPrincipal previous = TenantContext.current();
        TenantContext.set(TenantPrincipal.platform("SOURCE_OWNER_LOOKUP"));
        try {
            return Optional.ofNullable(sourceMapper.selectOwnerBySourceNo(sourceNo));
        } finally {
            if (previous == null) {
                TenantContext.clear();
            } else {
                TenantContext.set(previous);
            }
        }
    }

    /** S08：某渠道首个 EFFECTIVE 号源（对账账单拉取按号源凭证装配）。 */
    @Override
    public Optional<String> firstEffectiveSource(String channelCode) {
        if (channelCode == null || channelCode.isBlank()) {
            return Optional.empty();
        }
        List<SourcePO> sources = sourceMapper.selectList(new Query<SourcePO>()
                .eq("channel_code", channelCode)
                .eq("status", "EFFECTIVE")
                .orderByAsc("id")
                .last("LIMIT 1"));
        return sources.isEmpty() ? Optional.empty()
                : Optional.ofNullable(sources.get(0).sourceNo);
    }

    private Optional<CostVersionPO> currentCostVersion(String channelCode, String sourceNo) {
        if (channelCode == null || channelCode.isBlank()) {
            return Optional.empty();
        }
        LocalDateTime now = LocalDateTime.now();
        if (sourceNo != null && !sourceNo.isBlank()) {
            // 号源级优先；同一层出现多条 EFFECTIVE 视为配置缺陷，拒绝加载（R8.2-10）。
            List<CostVersionPO> sourceLevels = costVersionMapper.selectList(new Query<CostVersionPO>()
                    .eq("channel_code", channelCode)
                    .eq("source_no", sourceNo)
                    .eq("status", "EFFECTIVE")
                    .le("effective_from", now)
                    .orderByDesc("effective_from").orderByDesc("id"));
            if (sourceLevels.size() > 1) {
                return Optional.empty();
            }
            if (sourceLevels.size() == 1) {
                return Optional.of(sourceLevels.get(0));
            }
            // ADR-0005：号源无独立版本时回退到渠道级（source_no IS NULL），不得误淘汰。
        }
        List<CostVersionPO> channelLevels = costVersionMapper.selectList(new Query<CostVersionPO>()
                .eq("channel_code", channelCode)
                .isNull("source_no")
                .eq("status", "EFFECTIVE")
                .le("effective_from", now)
                .orderByDesc("effective_from").orderByDesc("id"));
        if (channelLevels.size() > 1) {
            return Optional.empty();
        }
        return channelLevels.isEmpty() ? Optional.empty() : Optional.of(channelLevels.get(0));
    }

    @Override
    public boolean directExclusive(String channelCode, String sourceNo) {
        if (sourceNo != null && !sourceNo.isBlank()) {
            SourcePO source = sourceMapper.selectOne(new Query<SourcePO>()
                    .eq("source_no", sourceNo).last("LIMIT 1"));
            return source != null && "DIRECT".equals(source.upstreamType);
        }
        ChannelPO channel = channelMapper.selectOne(new Query<ChannelPO>()
                .eq("channel_code", channelCode).last("LIMIT 1"));
        return channel != null && "L0".equals(channel.coopLevel);
    }
}
