package com.pay.milipay.contracts.channel;

import java.util.List;
import java.util.Set;

/**
 * 渠道/号源只读契约。merchant、route 只能经由本接口读取渠道能力，禁止直查渠道表。
 * 只返回可路由所需的公开快照；密钥、证书、上游地址不得出现在 DTO。
 */
public interface ChannelQueryApi {

    String CONTRACT_VERSION = "v3";

    /**
     * 当前生效成本版本快照。归属快照要求可追溯的成本版本号，路由决策 VO 不再重复携带。
     *
     * @param channelCode 渠道
     * @param sourceNo    号源；空表示取该渠道任一当前成本版本
     */
    record CostSnapshot(String channelCode, String sourceNo, String versionNo, String ownerTenantId,
                        java.time.LocalDateTime effectiveFrom, Integer costBp) {

        /** 兼容旧构造：未解析到 cost_bp。 */
        public CostSnapshot(String channelCode, String sourceNo, String versionNo,
                            String ownerTenantId, java.time.LocalDateTime effectiveFrom) {
            this(channelCode, sourceNo, versionNo, ownerTenantId, effectiveFrom, null);
        }
    }

    /**
     * 可用号源快照。只返回状态、额度、成本、能力位、健康等路由所需字段。
     * 成本字段对服务商/商户 DTO 由调用方裁剪，契约本身不暴露给前端。
     */
    record SourceSnapshot(String sourceNo, String channelCode, String ownerTenantId,
                          String status, long remainQuotaFen, long costFen,
                          Set<String> scenes, Set<String> capabilities, int healthScore) {
    }

    List<SourceSnapshot> availableSources(String tenantId, String channelCode, String scene);

    Set<String> capabilities(String channelCode);

    /** 渠道是否可路由：开关开启、当前不在维护窗口。 */
    boolean routable(String channelCode);

    /** S01 ⑥：渠道当前是否处于维护窗口（与"停用/离线"区分，用于路由原因回传）。 */
    default boolean maintenanceActive(String channelCode) {
        return false;
    }

    /** 该渠道/号源是否直连专属（进件入口判定第①步）。 */
    boolean directExclusive(String channelCode, String sourceNo);

    /** 当前生效成本版本；无配置返回 empty（调用方不得用占位版本落单）。 */
    java.util.Optional<CostSnapshot> currentCost(String channelCode, String sourceNo);

    /**
     * 号源归属租户（凭证登记主体）。M08：退款/查单/关单按此租户取号源凭证；
     * 号源不存在返回 empty，调用方不得回落商户租户。
     */
    java.util.Optional<String> ownerTenantOf(String sourceNo);

    /**
     * F06：某服务商名下可用号源的最低成本费率（bp）。无可用成本版本返回 empty，
     * 调用方必须拒绝保存，不得用 0 或其他占位值放行。
     */
    java.util.OptionalInt lowestCostBp(String ownerTenantId);

    /**
     * F06：该商户可用号源（source_allocation ACTIVE）的最低成本费率。
     * 未实现/无分配返回 empty，调用方必须直接拒绝（fail-closed），禁止回退
     * 服务商全量最低价或其他占位值——否则多号源商户可能被低于实际成本定价。
     */
    default java.util.OptionalInt lowestCostBpForMerchant(String mchNo, String ownerTenantId) {
        return java.util.OptionalInt.empty();
    }

    /**
     * S08：某渠道首个 EFFECTIVE 号源（对账账单拉取用：账单接口按号源凭证调）。
     * 无号源返回 empty，调用方不得猜测凭证。
     */
    default java.util.Optional<String> firstEffectiveSource(String channelCode) {
        return java.util.Optional.empty();
    }
}
