package com.pay.milipay.contracts.channel;

import com.pay.milipay.adapters.spi.ChannelAdapter;

/**
 * 号源级适配器提供者（M08）。
 *
 * <p>发往渠道的请求必须使用"下单时那个号源"的凭证，禁止按渠道取进程内全局单例。
 * 实现方委托号源凭证装配逻辑（{@code SourceAdapterResolver}）。</p>
 */
public interface ChannelAdapterProviderApi {

    /**
     * 按号源装配适配器。
     *
     * @param channelCode    渠道编码
     * @param ownerTenantId  号源归属租户（凭证登记主体）
     * @param sourceNo       号源标识
     * @return 已装配的适配器
     * @throws com.pay.milipay.adapters.spi.AdapterNotReadyException 号源无生效凭证或装配失败
     */
    ChannelAdapter resolve(String channelCode, String ownerTenantId, String sourceNo);

    /**
     * P-D1：按号源 + 商户级映射装配适配器（服务商子商户号 / 支付宝令牌取台账）。
     *
     * @param mchNo       商户号（台账 tenant_id = mch_no）
     * @param mchTenantId 商户租户；为空时按 mchNo 处理
     */
    default ChannelAdapter resolve(String channelCode, String ownerTenantId, String sourceNo,
                                   String mchNo, String mchTenantId) {
        return resolve(channelCode, ownerTenantId, sourceNo);
    }

    /**
     * 按号源装配适配器，归属租户由号源台账反查。
     *
     * @param channelCode 渠道编码
     * @param sourceNo    号源标识
     * @throws com.pay.milipay.adapters.spi.AdapterNotReadyException 号源为空、归属租户未知或装配失败
     */
    ChannelAdapter resolveBySource(String channelCode, String sourceNo);

    /**
     * P-D1：按号源反查归属租户后，再按商户台账装配（退款/查单/关单必须使用商户级子商户号与令牌）。
     */
    default ChannelAdapter resolveBySource(String channelCode, String sourceNo,
                                           String mchNo, String mchTenantId) {
        return resolveBySource(channelCode, sourceNo);
    }

    /** 契约版本：新增号源装配入口，调用方按版本感知。 */
    String CONTRACT_VERSION = "v1";
}
