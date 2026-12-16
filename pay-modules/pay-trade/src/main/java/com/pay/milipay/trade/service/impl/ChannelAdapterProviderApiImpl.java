package com.pay.milipay.trade.service.impl;

import com.pay.milipay.adapters.factory.ChannelAdapterFactory;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.contracts.channel.ChannelAdapterProviderApi;
import com.pay.milipay.contracts.channel.ChannelApiConfigApi;
import com.pay.milipay.contracts.channel.ChannelCredentialApi;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 号源级适配器提供者（M08）：实现 {@link ChannelAdapterProviderApi}，委托 {@link SourceAdapterResolver}。
 *
 * <p>退款、未知态查单、关单不再按渠道取进程内全局单例，而是用"下单时那个号源"的凭证装配，
 * 避免多服务商场景下以另一个商户号的身份发请求。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class ChannelAdapterProviderApiImpl implements ChannelAdapterProviderApi {

    private final SourceAdapterResolver resolver;
    private final ChannelQueryApi channelQueryApi;

    /** M06：网关配置（按号源装配路径同样生效）。 */
    @org.springframework.beans.factory.annotation.Value(
            "${pay.channel.wxpay.base-url:https://api.mch.weixin.qq.com}")
    private String wxBaseUrl;

    @org.springframework.beans.factory.annotation.Value(
            "${pay.channel.alipay.gateway:https://openapi.alipay.com/gateway.do}")
    private String alipayGateway;

    public ChannelAdapterProviderApiImpl(
            ObjectProvider<ChannelCredentialApi> credentialApi,
            ObjectProvider<ChannelApiConfigApi> apiConfigApi,
            ObjectProvider<ChannelQueryApi> channelQueryApi,
            ObjectProvider<com.pay.milipay.contracts.channel.ChannelMerchantMappingApi> mappingApi,
            List<ChannelAdapter> fallbackAdapters,
            @org.springframework.beans.factory.annotation.Value(
                    "${pay.channel.alipay.sandbox-gateway:https://openapi-sandbox.dl.alipaydev.com/gateway.do}")
            String alipaySandboxGateway) {
        this.resolver = new SourceAdapterResolver(new ChannelAdapterFactory(),
                credentialApi.getIfAvailable(), apiConfigApi.getIfAvailable(),
                mappingApi.getIfAvailable(),
                fallbackAdapters == null ? Map.of() : fallbackAdapters.stream()
                        .collect(Collectors.toMap(ChannelAdapter::channelCode, a -> a,
                                (a, b) -> a)));
        this.resolver.setAlipaySandboxGateway(alipaySandboxGateway);
        this.channelQueryApi = channelQueryApi.getIfAvailable();
    }

    @jakarta.annotation.PostConstruct
    void applyGatewayConfig() {
        this.resolver.setGateways(wxBaseUrl, alipayGateway, null);
    }

    @Override
    public ChannelAdapter resolve(String channelCode, String ownerTenantId, String sourceNo) {
        if (ownerTenantId == null || ownerTenantId.isBlank()) {
            throw new AdapterNotReadyException("号源归属租户为空: " + sourceNo);
        }
        return resolver.resolve(channelCode, ownerTenantId, sourceNo);
    }

    @Override
    public ChannelAdapter resolve(String channelCode, String ownerTenantId, String sourceNo,
                                  String mchNo, String mchTenantId) {
        if (ownerTenantId == null || ownerTenantId.isBlank()) {
            throw new AdapterNotReadyException("号源归属租户为空: " + sourceNo);
        }
        return resolver.resolve(channelCode, ownerTenantId, sourceNo, mchNo,
                mchTenantId == null || mchTenantId.isBlank() ? mchNo : mchTenantId);
    }

    @Override
    public ChannelAdapter resolveBySource(String channelCode, String sourceNo) {
        if (sourceNo == null || sourceNo.isBlank()) {
            throw new AdapterNotReadyException("号源为空");
        }
        if (channelQueryApi == null) {
            throw new AdapterNotReadyException("号源归属查询不可用: " + sourceNo);
        }
        String ownerTenantId = channelQueryApi.ownerTenantOf(sourceNo).orElse(null);
        if (ownerTenantId == null || ownerTenantId.isBlank()) {
            throw new AdapterNotReadyException("号源归属租户未知: " + sourceNo);
        }
        return resolve(channelCode, ownerTenantId, sourceNo);
    }

    @Override
    public ChannelAdapter resolveBySource(String channelCode, String sourceNo,
                                          String mchNo, String mchTenantId) {
        if (sourceNo == null || sourceNo.isBlank()) {
            throw new AdapterNotReadyException("号源为空");
        }
        if (channelQueryApi == null) {
            throw new AdapterNotReadyException("号源归属查询不可用: " + sourceNo);
        }
        String ownerTenantId = channelQueryApi.ownerTenantOf(sourceNo).orElse(null);
        if (ownerTenantId == null || ownerTenantId.isBlank()) {
            throw new AdapterNotReadyException("号源归属租户未知: " + sourceNo);
        }
        if (mchNo == null || mchNo.isBlank()) {
            return resolve(channelCode, ownerTenantId, sourceNo);
        }
        return resolve(channelCode, ownerTenantId, sourceNo, mchNo,
                mchTenantId == null || mchTenantId.isBlank() ? mchNo : mchTenantId);
    }
}
