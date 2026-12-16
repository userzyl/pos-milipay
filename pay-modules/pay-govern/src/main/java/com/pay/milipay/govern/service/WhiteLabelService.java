package com.pay.milipay.govern.service;

import com.pay.milipay.govern.domain.branding.DomainBindingRules;
import com.pay.milipay.govern.domain.branding.WhiteLabelLayers;

/**
 * §3.10 B-29 白标与自有域绑定。
 *
 * <p>解析口径：三级 → 二级 → 一级，<b>逐字段继承</b>；合规文案任何层级不可覆盖；
 * 渠道回调永不用租户域。</p>
 */
public interface WhiteLabelService {

    /** 写入某层配置（越界字段直接拒绝）。 */
    void saveLayer(String tenantId, WhiteLabelLayers.Level level, String ownerNo,
                   java.util.Map<WhiteLabelLayers.Field, String> values, String operator);

    /** 读取某层配置（未配置字段为 null，表示继承上一层）。 */
    WhiteLabelLayers.Layer layerOf(String tenantId, WhiteLabelLayers.Level level, String ownerNo);

    /** 解析出租户最终生效的品牌配置（逐字段继承）。 */
    java.util.Map<WhiteLabelLayers.Field, WhiteLabelLayers.Resolved> resolve(
            String tenantId, String spNo);

    /** 开通/关闭白标；未开通不显示自有域配置入口。 */
    void setEnabled(String tenantId, String level, String ownerNo, boolean enabled, String operator);

    /**
     * 登记域名（子域或自有域）并推进到下一步校验。
     *
     * @param isPlatformPrimaryDomain 仅 CALLBACK 类型需要：是否平台主域
     */
    void bindDomain(String tenantId, String domain, DomainBindingRules.DomainType type,
                    boolean isPlatformPrimaryDomain, String proof, String operator);

    /** 推进域名校验到指定步骤（必须按四步顺序）。 */
    void advanceDomain(String tenantId, String domain, DomainBindingRules.VerifyStep to,
                       String reviewer, String operator);

    /** 域名是否可用于展示（自有域需四步完成）。 */
    boolean domainUsable(String tenantId, String domain);
}
