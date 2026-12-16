package com.pay.milipay.adapters.wxpay.v2;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** S13 / V202：撤销（recall=Y 重调、15 秒闸门、USERPAYING 不可撤销）。 */
class WxV2ReverseApiTest {

    private static final String KEY = "0123456789abcdef0123456789abcdef";

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static ChannelAdapter.ReverseCommand command() {
        return new ChannelAdapter.ReverseCommand("T1", "PAY1", "CH1", 1000L, "查单不明确");
    }

    private HttpServer start(Map<String, String> response, AtomicInteger counter,
                             AtomicReference<String> captured) throws Exception {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/secapi/pay/reverse", exchange -> {
            counter.incrementAndGet();
            captured.set(new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            WxV2Client client = new WxV2Client(new WxV2Client.Config(
                    "http://127.0.0.1:" + http.getAddress().getPort(), KEY, null,
                    "private", "cert"));
            Map<String, String> signed = client.signedParams(response);
            byte[] bytes = WxV2Client.toXml(signed).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        http.start();
        this.server = http;
        return http;
    }

    private WxV2ReverseApi api(int port) {
        return new WxV2ReverseApi(new WxV2Client(new WxV2Client.Config(
                "http://127.0.0.1:" + port, KEY, null, "private", "cert")),
                "/secapi/pay/reverse", "sp-app", "sp-mch", "sub-app", "sub-mch", true);
    }

    private static Map<String, String> response(String resultCode, String recall,
                                                String errCode) {
        Map<String, String> response = new LinkedHashMap<>();
        response.put("return_code", "SUCCESS");
        response.put("result_code", resultCode);
        if (recall != null) {
            response.put("recall", recall);
        }
        if (errCode != null) {
            response.put("err_code", errCode);
        }
        return response;
    }

    @Test
    void successWithoutRecallReturnsSuccess() throws Exception {
        AtomicInteger counter = new AtomicInteger();
        AtomicReference<String> captured = new AtomicReference<>();
        HttpServer http = start(response("SUCCESS", "N", null), counter, captured);

        WxV2ReverseApi.Result result = api(http.getAddress().getPort())
                .reverse(command(), LocalDateTime.now().minusMinutes(1));

        assertThat(result.state()).isEqualTo(ChannelState.SUCCESS);
        assertThat(counter.get()).isEqualTo(1);
        assertThat(captured.get()).contains("<transaction_id>CH1</transaction_id>")
                .contains("<sub_mch_id>sub-mch</sub_mch_id>");
    }

    @Test
    void recallIsRetriedUpToThreeTimesThenFails() throws Exception {
        AtomicInteger counter = new AtomicInteger();
        HttpServer http = start(response("SUCCESS", "Y", null), counter,
                new AtomicReference<>());

        WxV2ReverseApi.Result result = api(http.getAddress().getPort())
                .reverse(command(), LocalDateTime.now().minusMinutes(1));

        assertThat(result.state()).isEqualTo(ChannelState.FAILED);
        assertThat(result.needRecall()).isTrue();
        assertThat(counter.get()).isEqualTo(3);
    }

    @Test
    void userPayingCannotBeReversed() throws Exception {
        AtomicInteger counter = new AtomicInteger();
        HttpServer http = start(response("FAIL", null, "USERPAYING"), counter,
                new AtomicReference<>());

        WxV2ReverseApi.Result result = api(http.getAddress().getPort())
                .reverse(command(), LocalDateTime.now().minusMinutes(1));

        assertThat(result.state()).isEqualTo(ChannelState.FAILED);
        assertThat(counter.get()).isEqualTo(1);
    }

    @Test
    void fifteenSecondGateRejectsBeforeRequest() throws Exception {
        AtomicInteger counter = new AtomicInteger();
        HttpServer http = start(response("SUCCESS", "N", null), counter,
                new AtomicReference<>());

        WxV2ReverseApi.Result result = api(http.getAddress().getPort())
                .reverse(command(), LocalDateTime.now());

        assertThat(result.state()).isEqualTo(ChannelState.FAILED);
        assertThat(result.rawStatus()).isEqualTo("LOCAL_GATE_15S");
        assertThat(counter.get()).isZero();
    }
}
