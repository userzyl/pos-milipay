package com.pay.milipay.adapters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.adapters.alipay.AlipayAdapter;
import com.pay.milipay.adapters.factory.ChannelAdapterFactory;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * §4.12.2–§4.12.4 / B-02：适配器实例按 (tenant, source, version) 隔离，
 * 禁止跨号源复用，禁止按 channelCode 取全局实例。
 */
class ChannelAdapterFactoryTest {

    private static String fakePem() {
        return "-----BEGIN PRIVATE KEY-----\n" + Base64.getEncoder().encodeToString(new byte[600])
                + "\n-----END PRIVATE KEY-----";
    }

    private static WxPayAdapter.Config wxConfig(String subMchId) {
        return new WxPayAdapter.Config(WxPayAdapter.Mode.SANDBOX, "appid", "mchid", "serial",
                fakePem(), "apiv3key", "https://api.mch.weixin.qq.com",
                Map.of("NATIVE", "/v3/pay/partner/transactions/native"),
                new WxPayAdapter.PartnerCredential("sp1", subMchId, "spAppId", "subAppId"));
    }

    private static ChannelAdapterFactory.AdapterSpec spec(String tenant, String source,
                                                          String version) {
        return new ChannelAdapterFactory.AdapterSpec(tenant, source, "WXPAY", version, true,
                wxConfig("sub-" + source), null,
                new ChannelAdapterFactory.ScenePaths(
                        Map.of("NATIVE", "/v3/pay/transactions/native"),
                        Map.of("NATIVE", "/v3/pay/partner/transactions/native")),
                "https://api.mch.weixin.qq.com");
    }

    @Test
    void sameSourceSameVersionReturnsSameInstance() {
        ChannelAdapterFactory factory = new ChannelAdapterFactory();
        ChannelAdapter first = factory.create(spec("T1", "S1", "VC0001"));
        ChannelAdapter second = factory.create(spec("T1", "S1", "VC0001"));

        assertThat(first).isSameAs(second);
        assertThat(factory.cachedSize()).isEqualTo(1);
    }

    @Test
    void differentSourceGetsDifferentInstance() {
        ChannelAdapterFactory factory = new ChannelAdapterFactory();
        ChannelAdapter a = factory.create(spec("T1", "S1", "VC0001"));
        ChannelAdapter b = factory.create(spec("T1", "S2", "VC0001"));

        assertThat(a).isNotSameAs(b);
        assertThat(factory.cachedSize()).isEqualTo(2);
    }

    @Test
    void differentTenantGetsDifferentInstance() {
        ChannelAdapterFactory factory = new ChannelAdapterFactory();
        ChannelAdapter a = factory.create(spec("T1", "S1", "VC0001"));
        ChannelAdapter b = factory.create(spec("T2", "S1", "VC0001"));

        assertThat(a).isNotSameAs(b);
    }

    @Test
    void versionRotationInvalidatesByKey() {
        ChannelAdapterFactory factory = new ChannelAdapterFactory();
        ChannelAdapter v1 = factory.create(spec("T1", "S1", "VC0001"));
        ChannelAdapter v2 = factory.create(spec("T1", "S1", "VC0002"));

        assertThat(v1).isNotSameAs(v2);
        factory.evict("T1", "S1", "VC0001", "WXPAY", true);
        assertThat(factory.cachedSize()).isEqualTo(1);
    }

    @Test
    void missingWxConfigIsNotReady() {
        ChannelAdapterFactory factory = new ChannelAdapterFactory();
        ChannelAdapterFactory.AdapterSpec noCredential = new ChannelAdapterFactory.AdapterSpec(
                "T1", "S1", "WXPAY", "VC0001", false, null, null,
                ChannelAdapterFactory.ScenePaths.empty(), null);

        assertThatThrownBy(() -> factory.create(noCredential))
                .isInstanceOf(AdapterNotReadyException.class);
    }

    @Test
    void unknownChannelIsRejected() {
        ChannelAdapterFactory factory = new ChannelAdapterFactory();
        ChannelAdapterFactory.AdapterSpec unknown = new ChannelAdapterFactory.AdapterSpec(
                "T1", "S1", "WECHAT_NEW", "VC0001", false, null, null,
                ChannelAdapterFactory.ScenePaths.empty(), null);

        assertThatThrownBy(() -> factory.create(unknown))
                .isInstanceOf(AdapterNotReadyException.class)
                .hasMessageContaining("未知渠道");
    }

    @Test
    void alipaySpecBuildsAdapter() {
        ChannelAdapterFactory factory = new ChannelAdapterFactory();
        AlipayAdapter.Config ali = new AlipayAdapter.Config(AlipayAdapter.Mode.SANDBOX, "2026001",
                fakePem(), fakePem(), "https://openapi.alipay.com/gateway.do",
                Map.of("NATIVE", "alipay.trade.precreate"));
        ChannelAdapterFactory.AdapterSpec spec = new ChannelAdapterFactory.AdapterSpec(
                "T1", "S1", "ALIPAY", "VC0001", false, null, ali,
                ChannelAdapterFactory.ScenePaths.empty(), null);

        assertThat(factory.create(spec)).isInstanceOf(AlipayAdapter.class);
    }

    @Test
    void cacheKeyContainsAllDimensions() {
        ChannelAdapterFactory.AdapterSpec spec = spec("T1", "S1", "VC0001");
        // P-D1：末尾为商户级主体（principalKey），无商户级映射时为空串
        assertThat(spec.cacheKey()).isEqualTo("T1|S1|VC0001|WXPAY|PARTNER|");
    }

    @Test
    void cacheEntryExpiresAfterTtl() {
        // TTL 注入为 1ms，保证两次调用之间必然过期（§4.12.4 TTL ≤ 10 分钟）
        ChannelAdapterFactory factory = new ChannelAdapterFactory(1L);
        ChannelAdapter first = factory.create(spec("T1", "S1", "VC0001"));
        try {
            Thread.sleep(5L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        ChannelAdapter second = factory.create(spec("T1", "S1", "VC0001"));

        assertThat(second).isNotSameAs(first);
        assertThat(factory.cachedSize()).isEqualTo(1);
    }
}
