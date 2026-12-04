package com.pay.milipay.adapters.alipay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.Signature;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 支付宝开放平台适配器（02/15）。
 *
 * <p>按官方 OpenAPI 规范：公共参数 + biz_content，参数按 key 字典序拼接后
 * RSA2（SHA256withRSA）签名，form 提交到网关。当前无应用私钥/支付宝公钥与沙箱应用，
 * **真实沙箱联调未完成**；simulation 模式只返回 PROCESSING，不伪造成功。</p>
 */
public class AlipayAdapter implements ChannelAdapter {

    public enum Mode { SIMULATION, SANDBOX, PROD }

    public record Config(Mode mode, String appId, String privateKeyPem, String alipayPublicKeyPem,
                         String gateway) {
    }

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final Config config;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).build();

    public AlipayAdapter(Config config) {
        this.config = config;
    }

    @Override
    public String channelCode() {
        return "ALIPAY";
    }

    @Override
    public Set<String> capabilities() {
        return Set.of("SUPPORT_REFUND", "SUPPORT_CLOSE", "SUPPORT_SPLIT", "SUPPORT_NOTIFY");
    }

    @Override
    public boolean ready() {
        if (config.mode() == Mode.SIMULATION) {
            return true;
        }
        return notBlank(config.appId()) && notBlank(config.privateKeyPem())
                && notBlank(config.alipayPublicKeyPem());
    }

    @Override
    public ChannelState pay(PayCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        try {
            Map<String, Object> biz = new LinkedHashMap<>();
            biz.put("out_trade_no", command.payNo());
            biz.put("total_amount", String.format("%.2f", command.amountFen() / 100.0));
            biz.put("subject", command.scene());
            if (command.notifyUrl() != null) {
                biz.put("notify_url", command.notifyUrl());
            }
            Map<String, String> params = commonParams("alipay.trade.precreate",
                    objectMapper.writeValueAsString(biz));
            return post(params);
        } catch (Exception e) {
            return ChannelState.SYSTEM_ERROR;
        }
    }

    @Override
    public ChannelState query(QueryCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        try {
            Map<String, String> params = commonParams("alipay.trade.query",
                    objectMapper.writeValueAsString(Map.of("out_trade_no", command.payNo())));
            return post(params);
        } catch (Exception e) {
            return ChannelState.SYSTEM_ERROR;
        }
    }

    @Override
    public ChannelState refund(RefundCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            // 仿真只用于资金链路测试，不触达渠道；真实退款仍要求凭据与沙箱联调
            return ChannelState.PROCESSING;
        }
        throw new AdapterNotReadyException(channelCode());
    }

    @Override
    public ChannelState split(SplitCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        throw new AdapterNotReadyException(channelCode());
    }

    @Override
    public ChannelState splitReverse(SplitCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        throw new AdapterNotReadyException(channelCode());
    }

    @Override
    public ChannelState close(CloseCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        try {
            Map<String, String> params = commonParams("alipay.trade.close",
                    objectMapper.writeValueAsString(Map.of("out_trade_no", command.payNo())));
            return post(params);
        } catch (Exception e) {
            return ChannelState.SYSTEM_ERROR;
        }
    }
    /** 支付宝异步通知验签：除 sign/sign_type 外按字典序拼接，RSA2 公钥验签。 */
    public boolean verifyNotify(java.util.Map<String, String> params) {
        if (params == null || params.get("sign") == null || config.alipayPublicKeyPem() == null) {
            return false;
        }
        String content = params.entrySet().stream()
                .filter(e -> !"sign".equals(e.getKey()) && !"sign_type".equals(e.getKey()))
                .filter(e -> e.getValue() != null && !e.getValue().isEmpty())
                .sorted(java.util.Map.Entry.comparingByKey())
                .map(e -> e.getKey() + "=" + e.getValue())
                .reduce((a, b) -> a + "&" + b).orElse("");
        try {
            java.security.Signature verifier = java.security.Signature.getInstance("SHA256withRSA");
            String pem = config.alipayPublicKeyPem().replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "").replaceAll("\s", "");
            verifier.initVerify(java.security.KeyFactory.getInstance("RSA")
                    .generatePublic(new java.security.spec.X509EncodedKeySpec(
                            java.util.Base64.getDecoder().decode(pem))));
            verifier.update(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return verifier.verify(java.util.Base64.getDecoder().decode(params.get("sign")));
        } catch (Exception e) {
            return false;
        }
    }

    public String probe() {
        if (config.mode() == Mode.SIMULATION) {
            return "SIMULATION";
        }
        requireReady();
        try {
            Map<String, String> params = commonParams("alipay.trade.query",
                    objectMapper.writeValueAsString(Map.of("out_trade_no", "PAY_PROBE_NOT_EXIST")));
            String form = params.entrySet().stream()
                    .map(e -> urlEncode(e.getKey()) + "=" + urlEncode(e.getValue()))
                    .reduce((a, b) -> a + "&" + b).orElse("");
            HttpRequest request = HttpRequest.newBuilder(URI.create(config.gateway()))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/x-www-form-urlencoded;charset=utf-8")
                    .header("Accept-Encoding", "identity")
                    .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8)).build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode node = objectMapper.readTree(response.body());
            JsonNode root = node.elements().hasNext() ? node.elements().next() : node;
            return "HTTP " + response.statusCode() + " " + root.path("code").asText("")
                    + " " + root.path("sub_code").asText("");
        } catch (Exception e) {
            return "ERROR " + e.getClass().getSimpleName();
        }
    }

    private ChannelState post(Map<String, String> params) {
        try {
            String form = params.entrySet().stream()
                    .map(e -> urlEncode(e.getKey()) + "=" + urlEncode(e.getValue()))
                    .reduce((a, b) -> a + "&" + b).orElse("");
            HttpRequest request = HttpRequest.newBuilder(URI.create(config.gateway()))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/x-www-form-urlencoded;charset=utf-8")
                    .header("Accept-Encoding", "identity")
                    .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8)).build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                return response.statusCode() >= 500 ? ChannelState.SYSTEM_ERROR : ChannelState.INTERFACE_ERROR;
            }
            JsonNode node = objectMapper.readTree(response.body());
            String code = node.path("alipay_trade_precreate_response").path("code").asText(
                    node.path("alipay_trade_query_response").path("code").asText(
                            node.path("alipay_trade_close_response").path("code").asText("")));
            if ("10000".equals(code)) {
                String tradeStatus = node.path("alipay_trade_query_response")
                        .path("trade_status").asText("");
                return mapTradeStatus(tradeStatus);
            }
            return "40004".equals(code) ? ChannelState.FAILED : ChannelState.INTERFACE_ERROR;
        } catch (Exception e) {
            return ChannelState.SYSTEM_ERROR;
        }
    }

    /** 公共参数 + sign；sign 不参与后续签名，但参与本次签名。 */
    private Map<String, String> commonParams(String method, String bizContent) {
        Map<String, String> params = new TreeMap<>();
        params.put("app_id", config.appId());
        params.put("method", method);
        params.put("format", "JSON");
        params.put("charset", "utf-8");
        params.put("sign_type", "RSA2");
        params.put("timestamp", LocalDateTime.now().format(TS));
        params.put("version", "1.0");
        params.put("biz_content", bizContent);
        params.put("sign", sign(params, config.privateKeyPem()));
        return params;
    }

    /**
     * 支付宝签名：除 sign 外按 key 字典序 `k=v&...`，RSA2 后 Base64。
     * 值保持原文，不做 URL 编码；空值不参与。
     */
    public static String sign(Map<String, String> params, String privateKeyPem) {
        String content = params.entrySet().stream()
                .filter(e -> !"sign".equals(e.getKey()) && e.getValue() != null && !e.getValue().isEmpty())
                .sorted(Map.Entry.comparingByKey())
                .map(e -> e.getKey() + "=" + e.getValue())
                .reduce((a, b) -> a + "&" + b).orElse("");
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(loadPrivateKey(privateKeyPem));
            signature.update(content.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (Exception e) {
            throw new IllegalStateException("alipay sign failed", e);
        }
    }

    static PrivateKey loadPrivateKey(String pem) throws Exception {
        String normalized = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
        return java.security.KeyFactory.getInstance("RSA")
                .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(
                        Base64.getDecoder().decode(normalized)));
    }

    private static ChannelState mapTradeStatus(String status) {
        return switch (status) {
            case "TRADE_SUCCESS", "TRADE_FINISHED" -> ChannelState.SUCCESS;
            case "TRADE_CLOSED" -> ChannelState.FAILED;
            case "WAIT_BUYER_PAY" -> ChannelState.PROCESSING;
            default -> ChannelState.PROCESSING;
        };
    }

    private void requireReady() {
        if (!ready()) {
            throw new AdapterNotReadyException(channelCode() + ": missing credentials");
        }
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
