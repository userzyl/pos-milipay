package com.pay.milipay.adapters.wxpay;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * P0-01：微信服务商模式的查单/关单/probe 必须走 /v3/pay/partner/*，
 * 直连模式路径与 body 保持原样。
 */
class WxPayAdapterPartnerPathTest {

    private static WxPayAdapter direct() {
        return new WxPayAdapter(new WxPayAdapter.Config(WxPayAdapter.Mode.SANDBOX, "appid",
                "direct-mch", "serial", "pem", "apiv3key",
                "https://api.mch.weixin.qq.com",
                Map.of("NATIVE", "/v3/pay/transactions/native")));
    }

    private static WxPayAdapter partner() {
        return new WxPayAdapter(new WxPayAdapter.Config(WxPayAdapter.Mode.SANDBOX, "appid",
                "sp-mch", "serial", "pem", "apiv3key",
                "https://api.mch.weixin.qq.com",
                Map.of("NATIVE", "/v3/pay/partner/transactions/native"),
                new WxPayAdapter.PartnerCredential("sp-mch", "sub-mch", "sp-app", "sub-app")));
    }

    @Test
    void partnerQueryUsesPartnerPathAndBothMchIds() {
        assertThat(partner().queryPath("PAY1"))
                .isEqualTo("/v3/pay/partner/transactions/out-trade-no/PAY1"
                        + "?sp_mchid=sp-mch&sub_mchid=sub-mch");
    }

    @Test
    void partnerProbeUsesPartnerQueryPath() {
        assertThat(partner().queryPath("PAY_PROBE_NOT_EXIST"))
                .startsWith("/v3/pay/partner/transactions/out-trade-no/");
    }

    @Test
    void partnerCloseUsesPartnerPathAndBody() throws Exception {
        WxPayAdapter adapter = partner();
        assertThat(adapter.closePath("PAY1"))
                .isEqualTo("/v3/pay/partner/transactions/out-trade-no/PAY1/close");
        assertThat(adapter.closeBody()).contains("\"sp_mchid\":\"sp-mch\"")
                .contains("\"sub_mchid\":\"sub-mch\"");
    }

    @Test
    void directQueryAndCloseKeepOriginalShape() throws Exception {
        WxPayAdapter adapter = direct();
        assertThat(adapter.queryPath("PAY1"))
                .isEqualTo("/v3/pay/transactions/out-trade-no/PAY1?mchid=direct-mch");
        assertThat(adapter.closePath("PAY1"))
                .isEqualTo("/v3/pay/transactions/out-trade-no/PAY1/close");
        assertThat(adapter.closeBody()).isEqualTo("{\"mchid\":\"direct-mch\"}");
    }
}
