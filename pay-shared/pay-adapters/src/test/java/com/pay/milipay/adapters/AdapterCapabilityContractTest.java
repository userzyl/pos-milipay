package com.pay.milipay.adapters;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.adapters.alipay.AlipayAdapter;
import com.pay.milipay.adapters.dcep.DcepAdapter;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.unionpay.UnionPayAdapter;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import org.junit.jupiter.api.Test;

/**
 * §4.12.1 / DEV-02：能力声明必须与实现一致——未实现的方法不得声明能力位。
 *
 * <p>银联与数币仍是骨架，能力位必须为空集；路由第 0 步即淘汰，
 * 而不是等下单时才抛 {@code AdapterNotReadyException} 污染成功率。</p>
 */
class AdapterCapabilityContractTest {

    @Test
    void skeletonAdaptersDeclareNoCapabilities() {
        ChannelAdapter unionPay = new UnionPayAdapter();
        ChannelAdapter dcep = new DcepAdapter();

        assertThat(unionPay.capabilities()).isEmpty();
        assertThat(unionPay.ready()).isFalse();
        assertThat(dcep.capabilities()).isEmpty();
        assertThat(dcep.ready()).isFalse();
    }

    @Test
    void implementedAdaptersDeclareExpectedCapabilities() {
        ChannelAdapter wx = new WxPayAdapter(new WxPayAdapter.Config(
                WxPayAdapter.Mode.SANDBOX, "appid", "mchid", "serial", "pem", "apiv3key",
                "https://api.mch.weixin.qq.com"));
        ChannelAdapter ali = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SANDBOX, "appid", "private", "public",
                "https://openapi.alipay.com/gateway.do"));

        assertThat(wx.capabilities()).contains("SUPPORT_REFUND", "SUPPORT_CLOSE");
        assertThat(ali.capabilities()).contains("SUPPORT_REFUND", "SUPPORT_CLOSE");
    }

    @Test
    void simulationModeDoesNotDeclareRealRefund() {
        // M05：仿真模式不声明退款能力，避免"可退"误判
        ChannelAdapter wx = new WxPayAdapter(new WxPayAdapter.Config(
                WxPayAdapter.Mode.SIMULATION, null, null, null, null, null,
                "https://api.mch.weixin.qq.com"));
        ChannelAdapter ali = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SIMULATION, null, null, null,
                "https://openapi.alipay.com/gateway.do"));

        assertThat(wx.capabilities()).doesNotContain("SUPPORT_REFUND");
        assertThat(ali.capabilities()).doesNotContain("SUPPORT_REFUND");
    }

    /** supports* 语义：空能力位即"渠道未开通"，调用方据此前置拒绝。 */
    @Test
    void emptyCapabilitiesMeanChannelNotOpened() {
        ChannelAdapter unionPay = new UnionPayAdapter();
        assertThat(unionPay.capabilities().contains("SUPPORT_REFUND")).isFalse();
        assertThat(unionPay.capabilities().contains("SUPPORT_CLOSE")).isFalse();
    }
}
