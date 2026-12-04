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
                        java.time.LocalDateTime effectiveFrom) {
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

    /** 该渠道/号源是否直连专属（进件入口判定第①步）。 */
    boolean directExclusive(String channelCode, String sourceNo);

    /** 当前生效成本版本；无配置返回 empty（调用方不得用占位版本落单）。 */
    java.util.Optional<CostSnapshot> currentCost(String channelCode, String sourceNo);
}
