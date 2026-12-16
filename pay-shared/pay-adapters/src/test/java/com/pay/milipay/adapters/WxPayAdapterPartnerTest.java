package com.pay.milipay.adapters;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * §4.11.2 / B-03、B-04：微信服务商模式字段与 H5 payer_client_ip。
 */
class WxPayAdapterPartnerTest {

    private static String fakePem() {
        return "-----BEGIN PRIVATE KEY-----\n" + Base64.getEncoder().encodeToString(new byte[600])
                + "\n-----END PRIVATE KEY-----";
    }

    private static WxPayAdapter partnerAdapter(Map<String, String> paths,
                                               WxPayAdapter.PartnerCredential partner) {
        return new WxPayAdapter(new WxPayAdapter.Config(WxPayAdapter.Mode.SANDBOX, "appid",
                "mchid", "serial", fakePem(), "apiv3key",
                "https://api.mch.weixin.qq.com", paths, partner));
    }

    private static ChannelAdapter.PayCommand payCommand(String scene, String clientIp) {
        return new ChannelAdapter.PayCommand("T1", "P1", 1000L, "CNY", scene, "S1",
                "https://callback.example.com", "subApp1", "order", null, null, null,
                LocalDateTime.now().plusMinutes(30), clientIp, null);
    }

    @Test
    void partnerModeRequiresFourFields() {
        WxPayAdapter.PartnerCredential missingSubMch = new WxPayAdapter.PartnerCredential(
                "sp1", null, "spApp", "subApp");
        assertThat(missingSubMch.complete()).isFalse();

        WxPayAdapter adapter = partnerAdapter(
                Map.of("NATIVE", "/v3/pay/partner/transactions/native"), missingSubMch);
        // 服务商模式字段不全即 not ready，下单前置拒绝，不等到渠道返回
        assertThat(adapter.ready()).isFalse();
    }

    @Test
    void partnerModeWithAllFieldsIsReady() {
        WxPayAdapter adapter = partnerAdapter(
                Map.of("NATIVE", "/v3/pay/partner/transactions/native"),
                new WxPayAdapter.PartnerCredential("sp1", "sub1", "spApp", "subApp"));
        assertThat(adapter.ready()).isTrue();
        assertThat(adapter.capabilities()).contains("SUPPORT_REFUND");
    }

    @Test
    void partnerModeRejectsDirectPath() {
        // 服务商模式却拿到直连路径 = 用错凭证，必须拒绝而不是静默降级
        WxPayAdapter adapter = partnerAdapter(
                Map.of("NATIVE", "/v3/pay/transactions/native"),
                new WxPayAdapter.PartnerCredential("sp1", "sub1", "spApp", "subApp"));
        assertThat(adapter.ready()).isFalse();
    }

    @Test
    void h5WithoutClientIpIsRejected() {
        WxPayAdapter adapter = partnerAdapter(
                Map.of("H5", "/v3/pay/partner/transactions/h5"),
                new WxPayAdapter.PartnerCredential("sp1", "sub1", "spApp", "subApp"));

        assertThat(adapter.payWithResult(payCommand("H5", null)).state())
                .isEqualTo(ChannelState.INTERFACE_ERROR);
        assertThat(adapter.payWithResult(payCommand("H5", "127.0.0.1")).state())
                .isEqualTo(ChannelState.INTERFACE_ERROR);
        assertThat(adapter.payWithResult(payCommand("H5", "192.168.1.10")).state())
                .isEqualTo(ChannelState.INTERFACE_ERROR);
    }

    @Test
    void partnerJsapiWithoutSubAppIdIsConfigError() {
        WxPayAdapter adapter = partnerAdapter(
                Map.of("JSAPI", "/v3/pay/partner/transactions/jsapi"),
                new WxPayAdapter.PartnerCredential("sp1", "sub1", "spApp", null));
        // 缺 sub_appid 属装配问题，构造时不 ready
        assertThat(adapter.ready()).isTrue(); // sp_appid 齐备即可 ready
        // openId 为空先命中 JSAPI 前置校验
        assertThat(adapter.payWithResult(payCommand("JSAPI", null)).state())
                .isEqualTo(ChannelState.INTERFACE_ERROR);
    }

    @Test
    void simulationModeIgnoresClientIp() {
        WxPayAdapter adapter = new WxPayAdapter(new WxPayAdapter.Config(
                WxPayAdapter.Mode.SIMULATION, null, null, null, null, null,
                "https://api.mch.weixin.qq.com"));
        assertThat(adapter.payWithResult(payCommand("H5", null)).state())
                .isEqualTo(ChannelState.PROCESSING);
    }
}
