package com.pay.milipay.contracts.merchant;

import java.util.List;
import java.util.Optional;

/**
 * 商户/服务商只读契约。交易、风控、治理不得直连商户库；
 * 商户绑定号源只允许经 ChannelQueryApi 读取渠道能力。
 */
public interface MerchantQueryApi {

    String CONTRACT_VERSION = "v2";

    record MerchantSnapshot(String mchNo, String tenantId, String spNo, String status,
                            String entryMode, String categoryCode, String riskLevel,
                            String reportStatus, String applymentState, String signUrl,
                            Boolean needAccountVerify) {

        /** 兼容旧构造：未带报备状态（F14 新增字段）。 */
        public MerchantSnapshot(String mchNo, String tenantId, String spNo, String status,
                                String entryMode, String categoryCode, String riskLevel) {
            this(mchNo, tenantId, spNo, status, entryMode, categoryCode, riskLevel, null,
                    null, null, null);
        }

        /** 兼容 F14 构造：带报备状态，未带进件展示字段。 */
        public MerchantSnapshot(String mchNo, String tenantId, String spNo, String status,
                                String entryMode, String categoryCode, String riskLevel,
                                String reportStatus) {
            this(mchNo, tenantId, spNo, status, entryMode, categoryCode, riskLevel,
                    reportStatus, null, null, null);
        }
    }

    Optional<MerchantSnapshot> find(String tenantId, String mchNo);

    /** 商户租户的主商户（P-MC-01 首页/profile）。 */
    /**
     * 当前商户：商户租户按单商户建模（26 T-75，tenant_id = 本商户 mch_no）。
     * 同一 tenant 出现多行属数据异常，实现必须 fail-closed 返回 empty，禁止任取一条。
     */
    default Optional<MerchantSnapshot> findPrimaryByTenant(String tenantId) {
        return Optional.empty();
    }

    /** 服务商名下商户只读列表（P-SP-01 首页聚合）。 */
    List<MerchantSnapshot> listBySp(String tenantId, String spNo);

    /** 商户层限额（分）；为空表示未配置，按上游渠道/号源限额执行。 */
    record LimitSnapshot(Long singleLimit, Long dailyLimit, Long monthlyLimit) {
    }

    /** 商户层限额（第四道）；未实现时返回 empty。 */
    default Optional<LimitSnapshot> limits(String tenantId, String mchNo) {
        return Optional.empty();
    }

    /**
     * 收款账户有效性（F-11 划付四道校核之一）：账号存在、属于该租户且状态 EFFECTIVE。
     *
     * <p><b>掩码口径（F09 P2，37 号报告 §5）</b>：{@code accountNo} 必须传
     * {@code account_no_mask}（SettleAccountService.mask 产物，形如 "****1234"），
     * <b>传全号一律判无效</b>（fail-closed）——全号不该在划付链路中出现，
     * 实现层对长度超过掩码形态（&gt;8 字符）的入参直接返回 false 并告警。</p>
     *
     * <p>默认返回 false 是 fail-closed；实现方必须查结算账户表确认。</p>
     */
    default boolean payoutAccountValid(String tenantId, String accountNo) {
        return false;
    }

    /**
     * F08：服务商状态（ENABLED/DISABLED/CLEARED）。未实现/查不到返回 empty，
     * 调用方只对"明确非 ENABLED"拒绝，避免把查询缺失当成停用。
     */
    default Optional<String> spStatus(String spNo) {
        return Optional.empty();
    }

    /**
     * S04（§7.1.1 硬规则 2）：直连商户是否"协议已签约且在有效期内 + 商户 ACTIVE"。
     * <b>直连专用</b>：实现委托 direct_profile（渠道商户号 + 协议版本 + expire_at）；
     * 未实现/查询缺失返回 false（fail-closed），调用方据此抛"未签约"而不是"系统异常"。
     *
     * <p>注意：下单闸门接线（pay-trade 下单前置调用）由下一批次簇完成，
     * 本簇只透出查询能力。</p>
     */
    default boolean signedAndActive(String tenantId, String mchNo) {
        return false;
    }

    /**
     * S04 / §6.12.3 过期处置（39 号清单遗留 4）：该商户是否存在已过期（status=EXPIRED）资质。
     *
     * <p><b>保守口径（注明）</b>：资质类型→"必备/非必备"映射数据当前缺失，按
     * "存在<b>任一</b> status=EXPIRED 资质即 true"的保守口径判定；映射数据补录后
     * 再收窄为"必备资质过期"。</p>
     *
     * <p>默认返回 false（实现未装配/查询缺失时<b>不误杀</b>正常交易）；
     * 调用方（TradeOrderServiceImpl 下单商户资料校验段 §9.1 #9）对 true 拒绝：
     * "存在过期资质，限制新增交易"。</p>
     */
    default boolean hasExpiredQualification(String tenantId, String mchNo) {
        return false;
    }
}
