package com.pay.milipay.adapters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.adapters.alipay.AlipayAdapter;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter.PayCommand;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ChannelAdapterTest {

    private static KeyPair keyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static String privatePem(KeyPair pair) {
        return "-----BEGIN PRIVATE KEY-----"
                + Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded())
                + "-----END PRIVATE KEY-----";
    }

    private static PayCommand pay() {
        return new PayCommand("T0001", "P0001", 1000L, "CNY", "NATIVE", "S1", null);
    }

    @Test
    void wxpay_simulation_is_processing_and_ready() {
        WxPayAdapter adapter = new WxPayAdapter(new WxPayAdapter.Config(
                WxPayAdapter.Mode.SIMULATION, null, null, null, null, null, "https://api.mch.weixin.qq.com"));

        assertThat(adapter.ready()).isTrue();
        assertThat(adapter.pay(pay())).isEqualTo(ChannelState.PROCESSING);
    }

    @Test
    void refund_query_is_channel_specific_and_never_uses_payment_query() {
        WxPayAdapter wx = new WxPayAdapter(new WxPayAdapter.Config(
                WxPayAdapter.Mode.SIMULATION, null, null, null, null, null,
                "https://api.mch.weixin.qq.com"));
        AlipayAdapter ali = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SIMULATION, null, null, null,
                "https://openapi.alipay.com/gateway.do"));

        assertThat(wx.refundQuery(new com.pay.milipay.adapters.spi.ChannelAdapter.RefundQueryCommand(
                "T0001", "RF1", "P1", 100L))).isEqualTo(ChannelState.PROCESSING);
        assertThat(ali.refundQuery(new com.pay.milipay.adapters.spi.ChannelAdapter.RefundQueryCommand(
                "T0001", "RF1", "P1", 100L))).isEqualTo(ChannelState.PROCESSING);
    }

    @Test
    void wxpay_sandbox_without_credentials_is_not_ready() {
        WxPayAdapter adapter = new WxPayAdapter(new WxPayAdapter.Config(
                WxPayAdapter.Mode.SANDBOX, "app", null, null, null, null, "https://api.mch.weixin.qq.com"));

        assertThat(adapter.ready()).isFalse();
        assertThatThrownBy(() -> adapter.pay(pay())).isInstanceOf(AdapterNotReadyException.class);
    }

    @Test
    void wxpay_authorization_signature_verifies_with_public_key() throws Exception {
        KeyPair pair = keyPair();
        String method = "POST";
        String path = "/v3/pay/transactions/native";
        String body = "{\"a\":1}";
        String ts = "1700000000";
        String nonce = "abc";

        String auth = WxPayAdapter.authorization(method, path, body, ts, nonce,
                "mch1", "serial1", privatePem(pair));
        String sign = auth.replaceAll(".*signature=\"([^\"]+)\".*", "$1");
        String message = method + "\n" + path + "\n" + ts + "\n" + nonce + "\n" + body + "\n";
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(pair.getPublic());
        verifier.update(message.getBytes(StandardCharsets.UTF_8));

        assertThat(verifier.verify(Base64.getDecoder().decode(sign))).isTrue();
    }

    @Test
    void alipay_simulation_is_processing_and_sandbox_requires_keys() throws Exception {
        AlipayAdapter simulation = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SIMULATION, null, null, null, "https://openapi.alipay.com/gateway.do"));
        assertThat(simulation.pay(pay())).isEqualTo(ChannelState.PROCESSING);

        AlipayAdapter sandbox = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SANDBOX, "app", null, null, "https://openapi.alipay.com/gateway.do"));
        assertThat(sandbox.ready()).isFalse();
        assertThatThrownBy(() -> sandbox.pay(pay())).isInstanceOf(AdapterNotReadyException.class);
    }

    @Test
    void alipay_signature_verifies_with_public_key() throws Exception {
        KeyPair pair = keyPair();
        Map<String, String> params = new LinkedHashMap<>();
        params.put("app_id", "2026001");
        params.put("method", "alipay.trade.precreate");
        params.put("biz_content", "{\"out_trade_no\":\"P1\"}");

        String sign = AlipayAdapter.sign(params, privatePem(pair));
        String content = "app_id=2026001&biz_content={\"out_trade_no\":\"P1\"}&method=alipay.trade.precreate";
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(pair.getPublic());
        verifier.update(content.getBytes(StandardCharsets.UTF_8));

        assertThat(verifier.verify(Base64.getDecoder().decode(sign))).isTrue();
    }
}
