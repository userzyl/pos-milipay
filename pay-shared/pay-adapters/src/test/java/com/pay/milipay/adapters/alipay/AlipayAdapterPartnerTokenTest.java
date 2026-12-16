package com.pay.milipay.adapters.alipay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * F15 阶段 1：支付宝服务商代调用必带 app_auth_token；令牌/产品未授权按未知。
 */
class AlipayAdapterPartnerTokenTest {

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static KeyPair rsa() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder().encodeToString(der)
                + "\n-----END " + type + "-----";
    }

    private AlipayAdapter adapter(int port, KeyPair merchant, KeyPair alipay, String token) {
        return new AlipayAdapter(new AlipayAdapter.Config(AlipayAdapter.Mode.SANDBOX,
                "app-1", pem("PRIVATE KEY", merchant.getPrivate().getEncoded()),
                pem("PUBLIC KEY", alipay.getPublic().getEncoded()),
                "http://127.0.0.1:" + port + "/gateway.do",
                Map.of("NATIVE", "alipay.trade.precreate"), token,
                AlipayAdapter.Config.SIGN_MODE_PUBLIC_KEY, null, null, null, true));
    }

    private static ChannelAdapter.PayCommand command() {
        return new ChannelAdapter.PayCommand("T1", "PAY1", 1000L, "CNY", "NATIVE", "S1",
                "https://cb", "app", "goods", null, null, null,
                java.time.LocalDateTime.now().plusMinutes(30), null, null, null);
    }

    private HttpServer start(String nodeText, KeyPair alipay) throws Exception {
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(alipay.getPrivate());
        signer.update(nodeText.getBytes(StandardCharsets.UTF_8));
        String sign = Base64.getEncoder().encodeToString(signer.sign());
        String body = "{\"alipay_trade_precreate_response\":" + nodeText
                + ",\"sign\":\"" + sign + "\"}";
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/gateway.do", exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        http.start();
        this.server = http;
        return http;
    }

    @Test
    void partnerModeWithoutTokenIsRejectedBeforeRequest() throws Exception {
        AlipayAdapter adapter = adapter(1, rsa(), rsa(), null);

        assertThatThrownBy(() -> adapter.payWithResult(command()))
                .isInstanceOf(AdapterNotReadyException.class)
                .hasMessageContaining("app_auth_token required");
    }

    @Test
    void authTokenErrorMapsToUnknownNotPaymentFailure() throws Exception {
        KeyPair merchant = rsa();
        KeyPair alipay = rsa();
        String node = "{\"code\":\"20001\",\"sub_code\":\"aop.invalid-app-auth-token\"}";
        HttpServer http = start(node, alipay);
        AlipayAdapter adapter = adapter(http.getAddress().getPort(), merchant, alipay, "token");

        ChannelAdapter.PayResult result = adapter.payWithResult(command());

        assertThat(result.state()).isEqualTo(ChannelState.UNKNOWN);
        assertThat(result.payParams()).containsEntry("reason", "AUTH_TOKEN_INVALID");
    }
}
