package com.pay.milipay.contracts.attribution;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 归属快照聚合契约（P2-07 D4）。trade 落单前一次性取齐七项归属信息，
 * 不分别扩展 RouteApi/MerchantQueryApi，避免交易层自行拼口径。
 */
public interface AttributionSnapshotApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 查询入参。
     *
     * @param tenantId   租户
     * @param mchNo      商户
     * @param appId      应用
     * @param channelCode 渠道
     * @param sourceNo   号源；直连可为空
     */
    record Query(String tenantId, String mchNo, String appId, String channelCode, String sourceNo) {
    }

    /**
     * 七项归属快照 + 费率快照（供下单时冻结）。
     *
     * @param bizOwner      商务归属服务商；直连/平台承接为 "0"
     * @param routeOwner    技术路由归属（成本版本所有者）
     * @param costVersion   成本版本号
     * @param rateVersion   费率版本号
     * @param rateBp        费率（基点）
     * @param fixedFeeFen   固定费（分）
     * @param capFeeFen     单笔封顶（分）
     */
    record Snapshot(String tenantId, String mchNo, String appId, String bizOwner, String routeOwner,
                    String channelCode, String sourceNo, String costVersion, String rateVersion,
                    int rateBp, Long fixedFeeFen, Long capFeeFen, LocalDateTime snapshotAt) {
    }

    /**
     * 解析快照。任一必要版本缺失返回 empty，调用方不得用占位值落单。
     */
    Optional<Snapshot> resolve(Query query);
}
