package com.pay.milipay.adapters;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.adapters.alipay.AlipayAdapter;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/**
 * §4.11.3 / §4.11.6 / DEV-05、DEV-27：
 * 金额只用 BigDecimal 换算；同步响应必须验签，篡改即拒。
 */
class AlipayAdapterAmountAndSyncVerifyTest {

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

    private static String publicPem(KeyPair pair) {
        return "-----BEGIN PUBLIC KEY-----"
                + Base64.getEncoder().encodeToString(pair.getPublic().getEncoded())
                + "-----END PUBLIC KEY-----";
    }

    private static String ss(KeyPair pair, String content) throws Exception {
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(pair.getPrivate());
        signer.update(content.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signer.sign());
    }

    @Test
    void largeAmountIsExactInBizContent() {
        // 99,999,999.99 元：double 路径在此量级已丢分，BigDecimal 必须精确。
        String yuan = com.pay.milipay.kernel.money.MoneyUnitConverter.fenToYuan(9_999_999_999L);
        assertThat(yuan).isEqualTo("99999999.99");
        assertThat(yuan).doesNotContain("E", "e");
    }

    @Test
    void syncResponseWithValidSignPasses() throws Exception {
        KeyPair pair = keyPair();
        String bizResponse = "{\"code\":\"10000\",\"msg\":\"Success\",\"out_trade_no\":\"P1\"}";
        String rawBody = "{\"alipay_trade_precreate_response\":" + bizResponse
                + ",\"sign\":\"" + ss(pair, bizResponse) + "\"}";

        AlipayAdapter adapter = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SANDBOX, "app", privatePem(pair), publicPem(pair),
                "https://openapi.alipay.com/gateway.do", java.util.Map.of("NATIVE", "alipay.trade.precreate")));

        assertThat(adapter.verifySyncResponse(rawBody, "alipay.trade.precreate")).isTrue();
    }

    @Test
    void syncResponseWithTamperedBodyIsRejected() throws Exception {
        KeyPair pair = keyPair();
        String bizResponse = "{\"code\":\"10000\",\"out_trade_no\":\"P1\"}";
        String sign = ss(pair, bizResponse);
        // 把金额掺进响应而不改签名——中间人伪造"支付成功"的典型形态。
        String tampered = "{\"alipay_trade_precreate_response\":{\"code\":\"10000\","
                + "\"out_trade_no\":\"P1\",\"total_amount\":\"0.01\"},\"sign\":\"" + sign + "\"}";

        AlipayAdapter adapter = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SANDBOX, "app", privatePem(pair), publicPem(pair),
                "https://openapi.alipay.com/gateway.do", java.util.Map.of("NATIVE", "alipay.trade.precreate")));

        assertThat(adapter.verifySyncResponse(tampered, "alipay.trade.precreate")).isFalse();
    }

    @Test
    void syncResponseWithoutSignIsRejected() throws Exception {
        KeyPair pair = keyPair();
        AlipayAdapter adapter = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SANDBOX, "app", privatePem(pair), publicPem(pair),
                "https://openapi.alipay.com/gateway.do", java.util.Map.of("NATIVE", "alipay.trade.precreate")));

        assertThat(adapter.verifySyncResponse(
                "{\"alipay_trade_precreate_response\":{\"code\":\"10000\"}}",
                "alipay.trade.precreate")).isFalse();
    }

    @Test
    void simulationModeSkipsSyncVerify() {
        AlipayAdapter adapter = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SIMULATION, null, null, null,
                "https://openapi.alipay.com/gateway.do"));
        assertThat(adapter.verifySyncResponse("{\"anything\":1}", "alipay.trade.precreate")).isTrue();
    }
}
