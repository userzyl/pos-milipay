package com.pay.milipay.contracts.channel;

import java.util.List;
import java.util.Set;

/**
 * 渠道/号源只读契约。merchant、route 只能经由本接口读取渠道能力，禁止直查渠道表。
 * 只返回可路由所需的公开快照；密钥、证书、上游地址不得出现在 DTO。
 */
public interface ChannelQueryApi {

    String CONTRACT_VERSION = "v2";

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
}
