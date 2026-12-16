package com.pay.milipay.adapters.alipay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.crypto.CertSnCalculator;
import com.pay.milipay.kernel.channel.ChannelState;
import com.sun.net.httpserver.HttpServer;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * F16：支付宝公钥证书模式。
 *
 * <p>覆盖：请求带 app_cert_sn/alipay_root_cert_sn（A05）、证书模式缺 SN 请求前拒绝（A08）、
 * 响应 alipay_cert_sn 与本地不一致判失败（A06）、查单应答被改按未知（A07）。</p>
 */
class AlipayAdapterCertModeTest {

    /** 测试证书（自签，仅测试用）：CN=Test Alipay Cert,O=Milipay，SN 由独立工具计算后固化。 */
    private static final String EXPECTED_SN = "f28dfe3c1b87539a83a032c72298b498";
    private static final String STORE_PASS = "changeit";

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static KeyStore keyStore() throws Exception {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream in = AlipayAdapterCertModeTest.class
                .getResourceAsStream("/alipay-test-cert.p12")) {
            store.load(in, STORE_PASS.toCharArray());
        }
        return store;
    }

    private static PrivateKey privateKey() throws Exception {
        return (PrivateKey) keyStore().getKey("test", STORE_PASS.toCharArray());
    }

    private static X509Certificate certificate() throws Exception {
        return (X509Certificate) keyStore().getCertificate("test");
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder().encodeToString(der)
                + "\n-----END " + type + "-----";
    }

    private static String certPem() throws Exception {
        return pem("CERTIFICATE", certificate().getEncoded());
    }

    private static String privateKeyPem() throws Exception {
        return pem("PRIVATE KEY", privateKey().getEncoded());
    }

    private AlipayAdapter adapter(int port, String appCertSn, String rootCertSn) throws Exception {
        return new AlipayAdapter(new AlipayAdapter.Config(AlipayAdapter.Mode.SANDBOX,
                "2014072300000001", privateKeyPem(), null,
                "http://127.0.0.1:" + port + "/gateway.do",
                Map.of("NATIVE", "alipay.trade.precreate", "QUERY", "alipay.trade.query"),
                null, AlipayAdapter.Config.SIGN_MODE_PUBLIC_CERT,
                appCertSn, rootCertSn, certPem()));
    }

    /** 起一个只回固定报文的网关；body 为已签好的完整响应。 */
    private HttpServer start(String responseBody, AtomicReference<String> captured)
            throws Exception {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/gateway.do", exchange -> {
            String form = new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8);
            if (captured != null) {
                captured.set(URLDecoder.decode(form, StandardCharsets.UTF_8));
            }
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        http.start();
        this.server = http;
        return http;
    }

    /** 用证书私钥对响应节点原文签名，并拼出完整报文（含 alipay_cert_sn）。 */
    private static String signedResponse(String field, String nodeText, String certSn,
                                         String signNodeText) throws Exception {
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(privateKey());
        signer.update(signNodeText.getBytes(StandardCharsets.UTF_8));
        String sign = Base64.getEncoder().encodeToString(signer.sign());
        return "{\"" + field + "\":" + nodeText + ",\"alipay_cert_sn\":\"" + certSn
                + "\",\"sign\":\"" + sign + "\"}";
    }

    @Test
    void certModeRequestCarriesCertSnsAndAcceptsSignedResponse() throws Exception {
        String node = "{\"code\":\"10000\",\"qr_code\":\"https://qr.alipay.com/abc\"}";
        String body = signedResponse("alipay_trade_precreate_response", node,
                EXPECTED_SN, node);
        AtomicReference<String> captured = new AtomicReference<>();
        HttpServer http = start(body, captured);

        ChannelAdapter.PayResult result = adapter(http.getAddress().getPort(),
                EXPECTED_SN, EXPECTED_SN).payWithResult(new ChannelAdapter.PayCommand(
                "T1", "PAY1", 1000L, "CNY", "NATIVE", "S1", "https://cb", "app",
                "goods", null, null, null, java.time.LocalDateTime.now().plusMinutes(30),
                null, null, null));

        assertThat(captured.get()).contains("app_cert_sn=" + EXPECTED_SN)
                .contains("alipay_root_cert_sn=" + EXPECTED_SN);
        assertThat(result.state()).isEqualTo(ChannelState.PROCESSING);
        assertThat(result.payParams()).containsEntry("qr_code", "https://qr.alipay.com/abc");
    }

    @Test
    void missingCertSnIsRejectedBeforeRequest() throws Exception {
        AlipayAdapter adapter = adapter(1, null, null);

        assertThatThrownBy(() -> adapter.payWithResult(new ChannelAdapter.PayCommand(
                "T1", "PAY1", 1000L, "CNY", "NATIVE", "S1", "https://cb", "app",
                "goods", null, null, null, java.time.LocalDateTime.now().plusMinutes(30),
                null, null, null)))
                .isInstanceOf(AdapterNotReadyException.class);
    }

    @Test
    void responseCertSnMismatchFailsVerification() throws Exception {
        AlipayAdapter adapter = adapter(1, EXPECTED_SN, EXPECTED_SN);
        String node = "{\"code\":\"10000\",\"qr_code\":\"https://qr.alipay.com/abc\"}";
        String body = signedResponse("alipay_trade_precreate_response", node,
                "deadbeefdeadbeefdeadbeefdeadbeef", node);

        assertThat(adapter.verifySyncResponse(body, "alipay.trade.precreate")).isFalse();
    }

    @Test
    void tamperedQueryResponseIsUnknown() throws Exception {
        String signedNode = "{\"code\":\"10000\",\"trade_status\":\"WAIT_BUYER_PAY\"}";
        String tamperedNode = "{\"code\":\"10000\",\"trade_status\":\"TRADE_SUCCESS\"}";
        String body = signedResponse("alipay_trade_query_response", tamperedNode,
                EXPECTED_SN, signedNode);
        HttpServer http = start(body, null);

        ChannelAdapter.QueryResult result = adapter(http.getAddress().getPort(),
                EXPECTED_SN, EXPECTED_SN).queryWithResult(new ChannelAdapter.QueryCommand(
                "T1", "PAY1", null, 1000L));

        assertThat(result.state()).isEqualTo(ChannelState.UNKNOWN);
    }

    @Test
    void localCertSnMatchesCalculator() throws Exception {
        assertThat(CertSnCalculator.certSn(certPem())).isEqualTo(EXPECTED_SN);
    }
}
