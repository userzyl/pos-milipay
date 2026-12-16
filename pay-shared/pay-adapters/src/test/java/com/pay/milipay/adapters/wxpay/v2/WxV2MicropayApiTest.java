package com.pay.milipay.adapters.wxpay.v2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** S13 / V201：付款码 V2 请求字段、状态映射与应答验签。 */
class WxV2MicropayApiTest {

    private static final String KEY = "0123456789abcdef0123456789abcdef";

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static ChannelAdapter.PayCommand command(String authCode) {
        return new ChannelAdapter.PayCommand("T1", "PAY1", 1000L, "CNY", "MICROPAY", "S1",
                "https://cb", null, "门店-分店-商品", null, null, authCode,
                LocalDateTime.now().plusMinutes(30), "203.0.113.10", null);
    }

    private WxV2Client client(int port) {
        return new WxV2Client(new WxV2Client.Config("http://127.0.0.1:" + port, KEY, null,
                "private", "cert"));
    }

    private HttpServer start(Map<String, String> response, AtomicReference<String> captured,
                             boolean tamperSign) throws Exception {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/pay/micropay", exchange -> {
            captured.set(new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            Map<String, String> signed = client(http.getAddress().getPort())
                    .signedParams(response);
            if (tamperSign) {
                signed.put("sign", "00000000000000000000000000000000");
            }
            byte[] bytes = WxV2Client.toXml(signed).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        http.start();
        this.server = http;
        return http;
    }

    private static Map<String, String> success() {
        Map<String, String> response = new LinkedHashMap<>();
        response.put("return_code", "SUCCESS");
        response.put("result_code", "SUCCESS");
        response.put("trade_type", "MICROPAY");
        response.put("transaction_id", "CH1");
        response.put("total_fee", "1000");
        response.put("cash_fee", "900");
        return response;
    }

    private WxV2MicropayApi api(int port) {
        return new WxV2MicropayApi(client(port), "/pay/micropay", "sp-app", "sp-mch",
                "sub-app", "sub-mch", true);
    }

    @Test
    void successfulPaymentSendsPartnerFieldsAndReturnsAmounts() throws Exception {
        AtomicReference<String> captured = new AtomicReference<>();
        HttpServer http = start(success(), captured, false);

        WxV2MicropayApi.Result result = api(http.getAddress().getPort())
                .micropay(command("134567890123456789"), "203.0.113.10");

        assertThat(result.state()).isEqualTo(ChannelState.SUCCESS);
        assertThat(result.channelOrderNo()).isEqualTo("CH1");
        assertThat(result.orderAmountFen()).isEqualTo(1000L);
        assertThat(result.payerAmountFen()).isEqualTo(900L);
        assertThat(captured.get())
                .contains("<appid>sp-app</appid>")
                .contains("<mch_id>sp-mch</mch_id>")
                .contains("<sub_mch_id>sub-mch</sub_mch_id>")
                .contains("<sub_appid>sub-app</sub_appid>")
                .contains("<total_fee>1000</total_fee>")
                .contains("<spbill_create_ip>203.0.113.10</spbill_create_ip>")
                .contains("<auth_code>134567890123456789</auth_code>");
    }

    @Test
    void userPayingIsProcessingNotFailure() throws Exception {
        Map<String, String> response = new LinkedHashMap<>();
        response.put("return_code", "SUCCESS");
        response.put("result_code", "FAIL");
        response.put("err_code", "USERPAYING");
        HttpServer http = start(response, new AtomicReference<>(), false);

        WxV2MicropayApi.Result result = api(http.getAddress().getPort())
                .micropay(command("134567890123456789"), "203.0.113.10");

        assertThat(result.state()).isEqualTo(ChannelState.PROCESSING);
    }

    @Test
    void systemErrorIsUnknownNotFailure() throws Exception {
        Map<String, String> response = new LinkedHashMap<>();
        response.put("return_code", "SUCCESS");
        response.put("result_code", "FAIL");
        response.put("err_code", "SYSTEMERROR");
        HttpServer http = start(response, new AtomicReference<>(), false);

        WxV2MicropayApi.Result result = api(http.getAddress().getPort())
                .micropay(command("134567890123456789"), "203.0.113.10");

        assertThat(result.state()).isEqualTo(ChannelState.UNKNOWN);
    }

    @Test
    void orderPaidIsProcessingSoQueryConfirmsInsteadOfFailing() throws Exception {
        Map<String, String> response = new LinkedHashMap<>();
        response.put("return_code", "SUCCESS");
        response.put("result_code", "FAIL");
        response.put("err_code", "ORDERPAID");
        HttpServer http = start(response, new AtomicReference<>(), false);

        WxV2MicropayApi.Result result = api(http.getAddress().getPort())
                .micropay(command("134567890123456789"), "203.0.113.10");

        assertThat(result.state()).isEqualTo(ChannelState.PROCESSING);
    }

    @Test
    void invalidSignatureIsNotTrusted() throws Exception {
        HttpServer http = start(success(), new AtomicReference<>(), true);

        WxV2MicropayApi.Result result = api(http.getAddress().getPort())
                .micropay(command("134567890123456789"), "203.0.113.10");

        assertThat(result.state()).isEqualTo(ChannelState.UNKNOWN);
    }

    @Test
    void internalServerIpIsRejectedBeforeRequest() throws Exception {
        HttpServer http = start(success(), new AtomicReference<>(), false);

        assertThatThrownBy(() -> api(http.getAddress().getPort())
                .micropay(command("134567890123456789"), "192.168.1.10"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("spbill_create_ip");
    }

    @Test
    void missingAuthCodeIsRejected() {
        assertThatThrownBy(() -> api(1).micropay(command(" "), "203.0.113.10"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("auth_code");
    }

    /** S13：付款码路径切到 V2 后，缺少 APIv2 凭证时 ready=false，能力位不声明被扫。 */
    @Test
    void adapterRequiresV2CredentialsWhenMicropayPathIsV2() {
        Map<String, String> paths = Map.of("MICROPAY", "/pay/micropay");
        WxPayAdapter withoutV2 = new WxPayAdapter(new WxPayAdapter.Config(
                WxPayAdapter.Mode.SANDBOX, "app", "mch", "serial", "private", "apiv3",
                "https://api.mch.weixin.qq.com", paths));
        WxPayAdapter withV2 = new WxPayAdapter(new WxPayAdapter.Config(
                WxPayAdapter.Mode.SANDBOX, "app", "mch", "serial", "private", "apiv3",
                "https://api.mch.weixin.qq.com", paths, null, null, null, KEY, "cert", null));

        assertThat(withoutV2.ready()).isFalse();
        assertThat(withoutV2.capabilities()).doesNotContain("SUPPORT_MICROPAY");
        assertThat(withV2.ready()).isTrue();
        assertThat(withV2.capabilities()).contains("SUPPORT_MICROPAY");
    }
}
