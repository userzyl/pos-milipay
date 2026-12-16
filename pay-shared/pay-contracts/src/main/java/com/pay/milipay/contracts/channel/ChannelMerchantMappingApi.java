package com.pay.milipay.contracts.channel;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

/**
 * 商户 × 渠道 × 号源映射契约（P-D1 / 裁决 1）。
 *
 * <p>号源保存服务商级凭证；商户级渠道身份（子商户号、子 AppID、支付宝授权令牌、
 * 报备状态、已开通场景）由本契约读取。快照含解密后的渠道商户号与令牌，
 * 只允许在装配链路内流转，不得写日志或序列化到响应。</p>
 */
public interface ChannelMerchantMappingApi {

    record MappingSnapshot(String tenantId, String mchNo, String spNo, String channelCode,
                           String sourceNo, String channelMerchantId, String subAppid,
                           String authAppId, String reportStatus, String channelApplyState,
                           Set<String> scenes, String appAuthToken, String tokenStatus,
                           LocalDateTime tokenReExpiresAt, LocalDateTime effectiveFrom,
                           LocalDateTime expireAt) {
    }

    /** 该商户在该号源是否已有生效台账；不存在时调用方按过渡期回退号源凭证。 */
    Optional<MappingSnapshot> findActive(String tenantId, String mchNo, String channelCode,
                                         String sourceNo);

    /**
     * 该商户在该渠道是否至少有一条生效台账（任一号源）。
     * 用于下单前置报备闸门的过渡期判定：台账存在时以台账为准，否则回退 {@code mch_profile}。
     */
    default boolean hasActiveMapping(String tenantId, String mchNo, String channelCode) {
        return false;
    }

    /**
     * P1-7（F14④"台账为准"口径）：查该商户在该渠道的最新一条台账，**不限状态**。
     *
     * <p>{@code sourceNo} 为空/空白时按渠道级取最新一条；非空时按"渠道 + 号源"取最新一条。
     * 返回非空即表示台账存在，调用方必须以台账状态为准——无 ACTIVE 台账
     * （FROZEN/REVOKED/EXPIRED 等）即拒绝，不得回退 {@code mch_profile}；
     * 返回空才表示台账完全无记录，允许过渡期回退 {@code mch_profile.report_status}。</p>
     */
    default Optional<MappingSnapshot> findLatestMapping(String tenantId, String mchNo,
                                                        String channelCode, String sourceNo) {
        return Optional.empty();
    }

    /** 场景是否已开通（{@code scenes_json}）。 */
    boolean sceneOpen(String tenantId, String mchNo, String channelCode, String sourceNo,
                      String scene);

    /** 回调/排查：按渠道商户号反查当前生效台账（仅 ACTIVE）。 */
    default Optional<MappingSnapshot> findByChannelMerchantId(String channelCode,
                                                              String channelMerchantId) {
        return Optional.empty();
    }

    /** 支付宝令牌是否可用；微信恒为 true（无令牌概念）。 */
    boolean hasUsableToken(String tenantId, String mchNo, String channelCode, String sourceNo);

    /** S02 预留：该号源下未完成映射的商户数。 */
    default int countUnfinishedBySource(String sourceNo) {
        return 0;
    }

    /** P-D3：按号源定位台账并更新状态（一致性巡检冻结/解冻）。 */
    default void markStatusBySource(String tenantId, String mchNo, String channelCode,
                                    String sourceNo, String status) {
    }

    /**
     * P-D3 → P-D1：进件回执 FINISHED + sub_mchid 后自动建立/激活台账。
     * 未实现时调用方可跳过。
     */
    default void registerFromApplyment(String tenantId, String mchNo, String spNo,
                                       String channelCode, String sourceNo,
                                       String channelMerchantId, String subAppid,
                                       String applymentId, String businessCode,
                                       Set<String> scenes) {
    }

    String CONTRACT_VERSION = "v1";
}
