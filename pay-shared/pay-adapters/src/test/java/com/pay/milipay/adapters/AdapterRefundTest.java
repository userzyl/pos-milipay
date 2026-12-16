package com.pay.milipay.adapters;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.adapters.alipay.AlipayAdapter;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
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
 * M05/M03：退款/退款查询的真实 HTTP 形态（本地 HttpServer，不触达渠道）。
 *
 * <p>微信：服务商退款 body 带 sub_mchid、应答带签名（PUB_KEY_ID_）且必须验签通过；
 * ABNORMAL 按未知。支付宝：fund_change=N 按未知，只有 REFUND_SUCCESS 判成功。</p>
 */
class AdapterRefundTest {

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static String pem(byte[] pkcs8) {
        return "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(pkcs8)
                + "\n-----END PRIVATE KEY-----";
    }

    private static String publicPem(byte[] x509) {
        return "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(x509)
                + "\n-----END PUBLIC KEY-----";
    }

    private static KeyPair rsa() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private HttpServer start(String path, String body, AtomicReference<String> captured,
                             KeyPair platformKeys) throws Exception {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext(path, exchange -> {
            String request = new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8);
            if (captured != null) {
                captured.set(request);
            }
            if (platformKeys != null) {
                try {
                    String timestamp = String.valueOf(System.currentTimeMillis() / 1000);
                    String nonce = "nonce";
                    String message = timestamp + "\n" + nonce + "\n" + body + "\n";
                    Signature signer = Signature.getInstance("SHA256withRSA");
                    signer.initSign(platformKeys.getPrivate());
                    signer.update(message.getBytes(StandardCharsets.UTF_8));
                    exchange.getResponseHeaders().add("Wechatpay-Timestamp", timestamp);
                    exchange.getResponseHeaders().add("Wechatpay-Nonce", nonce);
                    exchange.getResponseHeaders().add("Wechatpay-Serial", "PUB_KEY_ID_TEST");
                    exchange.getResponseHeaders().add("Wechatpay-Signature",
                            Base64.getEncoder().encodeToString(signer.sign()));
                } catch (Exception e) {
                    throw new java.io.IOException(e);
                }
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

    private WxPayAdapter wx(int port, String privateKeyPem, String platformPublicKeyPem) {
        return new WxPayAdapter(new WxPayAdapter.Config(WxPayAdapter.Mode.SANDBOX,
                "sp-app", "sp-mch", "serial", privateKeyPem, "apiv3key",
                "http://127.0.0.1:" + port,
                Map.of("NATIVE", "/v3/pay/partner/transactions/native",
                        "REFUND", "/v3/refund/domestic/refunds",
                        "REFUND_QUERY", "/v3/refund/domestic/refunds/{out_refund_no}"),
                new WxPayAdapter.PartnerCredential("sp-mch", "sub-mch", "sp-app", "sub-app"),
                platformPublicKeyPem));
    }

    @Test
    void wxPartnerRefundSendsSubMchidAndVerifiesSignature() throws Exception {
        KeyPair merchant = rsa();
        KeyPair platform = rsa();
        AtomicReference<String> captured = new AtomicReference<>();
        HttpServer http = start("/v3/refund/domestic/refunds",
                "{\"status\":\"SUCCESS\"}", captured, platform);
        WxPayAdapter adapter = wx(http.getAddress().getPort(),
                pem(merchant.getPrivate().getEncoded()),
                publicPem(platform.getPublic().getEncoded()));

        ChannelState state = adapter.refund(new ChannelAdapter.RefundCommand(
                "T1", "RF1", "PAY1", 100L, 1000L, "test"));

        assertThat(state).isEqualTo(ChannelState.SUCCESS);
        assertThat(captured.get()).contains("\"sub_mchid\":\"sub-mch\"")
                .contains("\"out_refund_no\":\"RF1\"")
                .contains("\"out_trade_no\":\"PAY1\"")
                .contains("\"refund\":100")
                .contains("\"total\":1000");
    }

    @Test
    void wxRefundWithBadSignatureIsUnknown() throws Exception {
        KeyPair merchant = rsa();
        KeyPair platform = rsa();
        KeyPair other = rsa();
        HttpServer http = start("/v3/refund/domestic/refunds",
                "{\"status\":\"SUCCESS\"}", null, other);
        WxPayAdapter adapter = wx(http.getAddress().getPort(),
                pem(merchant.getPrivate().getEncoded()),
                publicPem(platform.getPublic().getEncoded()));

        assertThat(adapter.refund(new ChannelAdapter.RefundCommand(
                "T1", "RF1", "PAY1", 100L, 1000L, null)))
                .isEqualTo(ChannelState.UNKNOWN);
    }

    @Test
    void wxAbnormalRefundIsUnknown() throws Exception {
        KeyPair merchant = rsa();
        KeyPair platform = rsa();
        HttpServer http = start("/v3/refund/domestic/refunds",
                "{\"status\":\"ABNORMAL\"}", null, platform);
        WxPayAdapter adapter = wx(http.getAddress().getPort(),
                pem(merchant.getPrivate().getEncoded()),
                publicPem(platform.getPublic().getEncoded()));

        assertThat(adapter.refund(new ChannelAdapter.RefundCommand(
                "T1", "RF1", "PAY1", 100L, 1000L, null)))
                .isEqualTo(ChannelState.UNKNOWN);
    }

    @Test
    void wxRefundRejectsIllegalRefundNoBeforeRequest() throws Exception {
        WxPayAdapter adapter = wx(1, "pem", null);

        assertThat(adapter.refund(new ChannelAdapter.RefundCommand(
                "T1", "RF:1", "PAY1", 100L, 1000L, null)))
                .isEqualTo(ChannelState.INTERFACE_ERROR);
    }

    @Test
    void wxPartnerRefundQueryVerifiesAndMapsProcessing() throws Exception {
        KeyPair merchant = rsa();
        KeyPair platform = rsa();
        HttpServer http = start("/v3/refund/domestic/refunds/RF1",
                "{\"status\":\"PROCESSING\"}", null, platform);
        WxPayAdapter adapter = wx(http.getAddress().getPort(),
                pem(merchant.getPrivate().getEncoded()),
                publicPem(platform.getPublic().getEncoded()));

        assertThat(adapter.refundQuery(new ChannelAdapter.RefundQueryCommand(
                "T1", "RF1", "PAY1", 100L)))
                .isEqualTo(ChannelState.PROCESSING);
    }

    private static String alipayResponse(String field, String content, KeyPair alipayKeys)
            throws Exception {
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(alipayKeys.getPrivate());
        signature.update(content.getBytes(StandardCharsets.UTF_8));
        String sign = Base64.getEncoder().encodeToString(signature.sign());
        return "{\"" + field + "\":" + content + ",\"sign\":\"" + sign + "\"}";
    }

    private AlipayAdapter alipay(int port, KeyPair merchantKeys, KeyPair alipayKeys) {
        return new AlipayAdapter(new AlipayAdapter.Config(AlipayAdapter.Mode.SANDBOX,
                "app", pem(merchantKeys.getPrivate().getEncoded()),
                publicPem(alipayKeys.getPublic().getEncoded()),
                "http://127.0.0.1:" + port + "/gateway.do",
                Map.of("REFUND", "alipay.trade.refund",
                        "REFUND_QUERY", "alipay.trade.fastpay.refund.query"),
                "token"));
    }

    @Test
    void alipayRefundFundChangeYIsSuccess() throws Exception {
        KeyPair merchant = rsa();
        KeyPair alipay = rsa();
        String body = alipayResponse("alipay_trade_refund_response",
                "{\"code\":\"10000\",\"fund_change\":\"Y\"}", alipay);
        HttpServer http = start("/gateway.do", body, null, null);
        AlipayAdapter adapter = alipay(http.getAddress().getPort(), merchant, alipay);

        assertThat(adapter.refund(new ChannelAdapter.RefundCommand(
                "T1", "RF1", "PAY1", 100L, 1000L, "test")))
                .isEqualTo(ChannelState.SUCCESS);
    }

    @Test
    void alipayRefundFundChangeNIsUnknown() throws Exception {
        KeyPair merchant = rsa();
        KeyPair alipay = rsa();
        String body = alipayResponse("alipay_trade_refund_response",
                "{\"code\":\"10000\",\"fund_change\":\"N\"}", alipay);
        HttpServer http = start("/gateway.do", body, null, null);
        AlipayAdapter adapter = alipay(http.getAddress().getPort(), merchant, alipay);

        assertThat(adapter.refund(new ChannelAdapter.RefundCommand(
                "T1", "RF1", "PAY1", 100L, 1000L, null)))
                .isEqualTo(ChannelState.UNKNOWN);
    }

    @Test
    void alipayRefundQueryOnlyRefundSuccessIsSuccess() throws Exception {
        KeyPair merchant = rsa();
        KeyPair alipay = rsa();
        String body = alipayResponse("alipay_trade_fastpay_refund_query_response",
                "{\"code\":\"10000\",\"refund_status\":\"REFUND_PROCESSING\"}", alipay);
        HttpServer http = start("/gateway.do", body, null, null);
        AlipayAdapter adapter = alipay(http.getAddress().getPort(), merchant, alipay);

        assertThat(adapter.refundQuery(new ChannelAdapter.RefundQueryCommand(
                "T1", "RF1", "PAY1", 100L)))
                .isEqualTo(ChannelState.PROCESSING);
    }
}
