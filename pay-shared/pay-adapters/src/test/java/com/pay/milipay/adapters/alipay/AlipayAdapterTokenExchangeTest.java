package com.pay.milipay.adapters.alipay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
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
 * P1-24 ①（A02/A03/A04 官方核实）：alipay.open.auth.token.app 换取。
 * 复用 call() 的公共参数组装与同步应答验签；换取请求不带 app_auth_token。
 */
class AlipayAdapterTokenExchangeTest {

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

    /** 假网关：对给定业务应答节点按支付宝私钥签名。 */
    private String startGateway(String nodeJson, KeyPair alipay) throws Exception {
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(alipay.getPrivate());
        signer.update(nodeJson.getBytes(StandardCharsets.UTF_8));
        String sign = Base64.getEncoder().encodeToString(signer.sign());
        String body = "{\"alipay_open_auth_token_app_response\":" + nodeJson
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
        return "http://127.0.0.1:" + http.getAddress().getPort() + "/gateway.do";
    }

    private AlipayAdapter adapter(String gatewayUrl, KeyPair merchant, KeyPair alipay) {
        return new AlipayAdapter(new AlipayAdapter.Config(AlipayAdapter.Mode.SANDBOX,
                "app-1", pem("PRIVATE KEY", merchant.getPrivate().getEncoded()),
                pem("PUBLIC KEY", alipay.getPublic().getEncoded()),
                gatewayUrl, Map.of(), null,
                AlipayAdapter.Config.SIGN_MODE_PUBLIC_KEY, null, null, null, false));
    }

    @Test
    void parsesOfficialResponseFieldsOnSuccess() throws Exception {
        KeyPair merchant = rsa();
        KeyPair alipay = rsa();
        String gatewayUrl = startGateway("{\"code\":\"10000\",\"msg\":\"Success\","
                + "\"user_id\":\"2088102150527498\",\"auth_app_id\":\"2013121100055554\","
                + "\"app_auth_token\":\"tok-plain-abc\",\"app_refresh_token\":\"ref-plain-xyz\","
                + "\"re_expires_in\":\"31536000\"}", alipay);
        AlipayAdapter adapter = adapter(gatewayUrl, merchant, alipay);

        AlipayAdapter.AppTokenExchange result = adapter.exchangeAppToken("auth-code-1");

        assertThat(result.ok()).isTrue();
        assertThat(result.userId()).isEqualTo("2088102150527498");
        assertThat(result.authAppId()).isEqualTo("2013121100055554");
        assertThat(result.appAuthToken()).isEqualTo("tok-plain-abc");
        assertThat(result.appRefreshToken()).isEqualTo("ref-plain-xyz");
        assertThat(result.reExpiresIn()).isEqualTo(31536000L);
    }

    @Test
    void gatewayBusinessErrorIsPassedThroughAsFailure() throws Exception {
        KeyPair merchant = rsa();
        KeyPair alipay = rsa();
        String gatewayUrl = startGateway("{\"code\":\"20001\",\"msg\":\"Insufficient permissions\","
                + "\"sub_code\":\"AUTH_CODE_NOT_VALID\"}", alipay);
        AlipayAdapter adapter = adapter(gatewayUrl, merchant, alipay);

        AlipayAdapter.AppTokenExchange result = adapter.exchangeAppToken("auth-code-1");

        assertThat(result.ok()).isFalse();
        assertThat(result.code()).isEqualTo("20001");
        assertThat(result.subCode()).isEqualTo("AUTH_CODE_NOT_VALID");
        assertThat(result.appAuthToken()).isNull();
    }

    @Test
    void simulationModeNeverFakesSuccess() {
        AlipayAdapter adapter = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SIMULATION, "app-1", null, null, "http://127.0.0.1:1/gateway.do"));

        AlipayAdapter.AppTokenExchange result = adapter.exchangeAppToken("auth-code-1");

        assertThat(result.ok()).isFalse();
        assertThat(result.code()).isEqualTo("SIMULATION");
    }

    @Test
    void blankAuthCodeIsRejected() throws Exception {
        KeyPair merchant = rsa();
        KeyPair alipay = rsa();
        AlipayAdapter adapter = adapter("http://127.0.0.1:1/gateway.do", merchant, alipay);

        assertThatThrownBy(() -> adapter.exchangeAppToken(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void missingCredentialsThrowsNotReady() throws Exception {
        KeyPair alipay = rsa();
        AlipayAdapter adapter = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.SANDBOX, "app-1", null,
                pem("PUBLIC KEY", alipay.getPublic().getEncoded()),
                "http://127.0.0.1:1/gateway.do"));

        assertThatThrownBy(() -> adapter.exchangeAppToken("auth-code-1"))
                .isInstanceOf(AdapterNotReadyException.class);
    }
}
