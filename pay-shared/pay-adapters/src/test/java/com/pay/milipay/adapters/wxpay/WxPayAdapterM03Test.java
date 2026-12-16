package com.pay.milipay.adapters.wxpay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * M03：服务商 JSAPI 付款人字段（sp_openid/sub_openid）、调起参数 appId/partnerId 配套、
 * openid 所属 appid 校验。
 */
class WxPayAdapterM03Test {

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

    private static String privatePem(KeyPair keys) {
        return "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";
    }

    private static String publicPem(KeyPair keys) {
        return "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(keys.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
    }

    private WxPayAdapter adapter(int port, KeyPair merchant, KeyPair platform) {
        return new WxPayAdapter(new WxPayAdapter.Config(WxPayAdapter.Mode.SANDBOX,
                "sp-app", "sp-mch", "SERIAL", privatePem(merchant), "apiv3key",
                "http://127.0.0.1:" + port,
                Map.of("JSAPI", "/v3/pay/partner/transactions/jsapi",
                        "NATIVE", "/v3/pay/partner/transactions/native"),
                new WxPayAdapter.PartnerCredential("sp-mch", "sub-mch", "sp-app", "sub-app"),
                publicPem(platform)));
    }

    private HttpServer start(String path, String body, String signedBody,
                             AtomicReference<String> captured, KeyPair platform) throws Exception {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext(path, exchange -> {
            String request = new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8);
            if (captured != null) {
                captured.set(request);
            }
            try {
                String timestamp = String.valueOf(System.currentTimeMillis() / 1000);
                String nonce = "n1";
                String message = timestamp + "\n" + nonce + "\n" + signedBody + "\n";
                Signature signer = Signature.getInstance("SHA256withRSA");
                signer.initSign(platform.getPrivate());
                signer.update(message.getBytes(StandardCharsets.UTF_8));
                exchange.getResponseHeaders().add("Wechatpay-Timestamp", timestamp);
                exchange.getResponseHeaders().add("Wechatpay-Nonce", nonce);
                exchange.getResponseHeaders().add("Wechatpay-Serial", "PUB_KEY_ID_TEST");
                exchange.getResponseHeaders().add("Wechatpay-Signature",
                        Base64.getEncoder().encodeToString(signer.sign()));
            } catch (Exception e) {
                throw new java.io.IOException(e);
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        http.start();
        this.server = http;
        return http;
    }

    private static ChannelAdapter.PayCommand command(String openIdAppId) {
        return new ChannelAdapter.PayCommand("T1", "PAY1", 1000L, "CNY", "JSAPI", "S1",
                "https://cb", "sub-app", "goods", "MINI", "OPENID", null,
                java.time.LocalDateTime.now().plusMinutes(30), "1.2.3.4", null, openIdAppId);
    }

    @Test
    void partnerJsapiUsesSubOpenidAndMatchingPrepayParams() throws Exception {
        KeyPair merchant = rsa();
        KeyPair platform = rsa();
        AtomicReference<String> captured = new AtomicReference<>();
        String body = "{\"prepay_id\":\"wx123\",\"transaction_id\":\"CH1\"}";
        HttpServer http = start("/v3/pay/partner/transactions/jsapi", body, body,
                captured, platform);
        WxPayAdapter adapter = adapter(http.getAddress().getPort(), merchant, platform);

        ChannelAdapter.PayResult result = adapter.payWithResult(command("sub-app"));

        assertThat(captured.get()).contains("\"sub_openid\":\"OPENID\"")
                .doesNotContain("\"openid\"");
        // JSAPI 调起参数按官方只用 appId/timeStamp/nonceStr/package/signType/paySign
        assertThat(result.payParams()).containsEntry("appId", "sub-app");
    }

    @Test
    void partnerJsapiUsesSpOpenidWhenSpAppIdInUse() throws Exception {
        KeyPair merchant = rsa();
        KeyPair platform = rsa();
        AtomicReference<String> captured = new AtomicReference<>();
        String body = "{\"prepay_id\":\"wx123\",\"transaction_id\":\"CH1\"}";
        HttpServer http = start("/v3/pay/partner/transactions/jsapi", body, body,
                captured, platform);
        WxPayAdapter adapter = adapter(http.getAddress().getPort(), merchant, platform);
        ChannelAdapter.PayCommand sp = new ChannelAdapter.PayCommand("T1", "PAY1", 1000L,
                "CNY", "JSAPI", "S1", "https://cb", "sp-app", "goods", "MINI", "OPENID", null,
                java.time.LocalDateTime.now().plusMinutes(30), "1.2.3.4", null, "sp-app");

        ChannelAdapter.PayResult result = adapter.payWithResult(sp);

        assertThat(captured.get()).contains("\"sp_openid\":\"OPENID\"");
        assertThat(result.payParams()).containsEntry("appId", "sp-app");
    }

    @Test
    void nativeValidSignatureReturnsCodeUrl() throws Exception {
        KeyPair merchant = rsa();
        KeyPair platform = rsa();
        String body = "{\"code_url\":\"weixin://wxpay/bizpayurl?pr=abc\"}";
        HttpServer http = start("/v3/pay/partner/transactions/native", body, body,
                new AtomicReference<>(), platform);
        WxPayAdapter adapter = adapter(http.getAddress().getPort(), merchant, platform);

        ChannelAdapter.PayResult result = adapter.payWithResult(new ChannelAdapter.PayCommand(
                "T1", "PAY1", 1000L, "CNY", "NATIVE", "S1", "https://cb", "sub-app",
                "goods", null, null, null, java.time.LocalDateTime.now().plusMinutes(30),
                null, null, null));

        assertThat(result.state()).isEqualTo(
                com.pay.milipay.kernel.channel.ChannelState.PROCESSING);
        assertThat(result.payParams()).containsEntry("code_url",
                "weixin://wxpay/bizpayurl?pr=abc");
    }

    @Test
    void nativeTamperedBodyIsUnknown() throws Exception {
        KeyPair merchant = rsa();
        KeyPair platform = rsa();
        String signed = "{\"code_url\":\"weixin://wxpay/bizpayurl?pr=abc\"}";
        String tampered = "{\"code_url\":\"weixin://wxpay/bizpayurl?pr=evil\"}";
        HttpServer http = start("/v3/pay/partner/transactions/native", tampered, signed,
                new AtomicReference<>(), platform);
        WxPayAdapter adapter = adapter(http.getAddress().getPort(), merchant, platform);

        ChannelAdapter.PayResult result = adapter.payWithResult(new ChannelAdapter.PayCommand(
                "T1", "PAY1", 1000L, "CNY", "NATIVE", "S1", "https://cb", "sub-app",
                "goods", null, null, null, java.time.LocalDateTime.now().plusMinutes(30),
                null, null, null));

        assertThat(result.state())
                .isEqualTo(com.pay.milipay.kernel.channel.ChannelState.UNKNOWN);
    }

    @Test
    void openidAppIdMismatchIsRejected() throws Exception {
        WxPayAdapter adapter = adapter(1, rsa(), rsa());

        assertThatThrownBy(() -> adapter.payWithResult(command("other-app")))
                .isInstanceOf(AdapterNotReadyException.class)
                .hasMessageContaining("appid 与 openid 不匹配");
    }
}
