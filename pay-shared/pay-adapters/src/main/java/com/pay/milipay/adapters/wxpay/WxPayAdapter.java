package com.pay.milipay.adapters.wxpay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.Signature;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 微信支付适配器（微信支付 APIv3，02/15）。
 *
 * <p>真实请求按 APIv3 规范：RSA-SHA256 商户私钥签名 Authorization，
 * 请求/响应 JSON，回调解密用 APIv3 密钥 AES-256-GCM（解密方法由回调处理器调用）。
 * 当前仓库无商户号/证书/APIv3 密钥，**真实沙箱联调未完成**；`mode=simulation`
 * 只返回 PROCESSING，不伪造成功，也不写渠道单号。</p>
 */
public class WxPayAdapter implements ChannelAdapter {

    public enum Mode { SIMULATION, SANDBOX, PROD }

    /** 配置只在构造时注入，不落库、不打日志。 */
    public record Config(Mode mode, String appId, String mchId, String serialNo,
                         String privateKeyPem, String apiV3Key, String baseUrl) {
    }

    private final Config config;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).build();

    public WxPayAdapter(Config config) {
        this.config = config;
    }

    @Override
    public String channelCode() {
        return "WXPAY";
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
        return notBlank(config.appId()) && notBlank(config.mchId()) && notBlank(config.serialNo())
                && notBlank(config.privateKeyPem());
    }

    @Override
    public ChannelState pay(PayCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        String body;
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("appid", config.appId());
            payload.put("mchid", config.mchId());
            payload.put("description", command.scene() + " order");
            payload.put("out_trade_no", command.payNo());
            payload.put("notify_url", command.notifyUrl());
            payload.put("amount", Map.of("total", command.amountFen(), "currency",
                    command.currency() == null ? "CNY" : command.currency()));
            body = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            return ChannelState.SYSTEM_ERROR;
        }
        return postJson("/v3/pay/transactions/native", body, false);
    }

    @Override
    public ChannelState query(QueryCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        String path = "/v3/pay/transactions/out-trade-no/" + command.payNo() + "?mchid=" + config.mchId();
        try {
            HttpResponse<String> response = httpClient.send(request("GET", path, "", true),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 200) {
                JsonNode node = objectMapper.readTree(response.body());
                return mapTradeState(node.path("trade_state").asText(""));
            }
            return response.statusCode() >= 500 ? ChannelState.SYSTEM_ERROR : ChannelState.INTERFACE_ERROR;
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
        String path = "/v3/pay/transactions/out-trade-no/" + command.payNo() + "/close";
        try {
            String body = objectMapper.writeValueAsString(Map.of("mchid", config.mchId()));
            HttpResponse<String> response = httpClient.send(request("POST", path, body, true),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 204 || response.statusCode() == 200) {
                return ChannelState.SUCCESS;
            }
            return response.statusCode() >= 500 ? ChannelState.SYSTEM_ERROR : ChannelState.INTERFACE_ERROR;
        } catch (Exception e) {
            return ChannelState.SYSTEM_ERROR;
        }
    }

    @Override
    public String probe() {
        if (config.mode() == Mode.SIMULATION) {
            return "SIMULATION";
        }
        requireReady();
        String path = "/v3/pay/transactions/out-trade-no/PAY_PROBE_NOT_EXIST?mchid=" + config.mchId();
        try {
            HttpResponse<String> response = httpClient.send(request("GET", path, "", true),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            String code = "";
            try {
                code = objectMapper.readTree(response.body()).path("code").asText("");
            } catch (Exception ignore) {
                // 非 JSON 响应只报状态码
            }
            return "HTTP " + response.statusCode() + " " + code;
        } catch (Exception e) {
            return "ERROR " + e.getClass().getSimpleName();
        }
    }

    private ChannelState postJson(String path, String body, boolean query) {
        try {
            HttpResponse<String> response = httpClient.send(request("POST", path, body, false),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 200) {
                // Native 下单返回 code_url，用户扫码前仍为处理中；不得直接判成功
                return ChannelState.PROCESSING;
            }
            return response.statusCode() >= 500 ? ChannelState.SYSTEM_ERROR : ChannelState.INTERFACE_ERROR;
        } catch (Exception e) {
            return ChannelState.SYSTEM_ERROR;
        }
    }

    private HttpRequest request(String method, String path, String body, boolean query) {
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String nonce = UUID.randomUUID().toString().replace("-", "");
        String authorization;
        try {
            authorization = authorization(method, path, body, timestamp, nonce, config.mchId(),
                    config.serialNo(), config.privateKeyPem());
        } catch (Exception e) {
            throw new AdapterNotReadyException(channelCode() + ": invalid private key");
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(config.baseUrl() + path))
                .timeout(Duration.ofSeconds(5))
                .header("Authorization", authorization)
                .header("Accept", "application/json")
                .header("Accept-Encoding", "identity")
                .header("Content-Type", "application/json");
        return "GET".equals(method) ? builder.GET().build()
                : builder.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
    }

    /**
     * 构造 APIv3 Authorization。待签串：`method\nurl\ntimestamp\nnonce\nbody\n`，
     * RSA-SHA256 后 Base64；查询串包含在 url 中。
     */
    public static String authorization(String method, String path, String body, String timestamp, String nonce,
                                String mchId, String serialNo, String privateKeyPem) throws Exception {
        String message = method + "\n" + path + "\n" + timestamp + "\n" + nonce + "\n" + body + "\n";
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(loadPrivateKey(privateKeyPem));
        signature.update(message.getBytes(StandardCharsets.UTF_8));
        String sign = Base64.getEncoder().encodeToString(signature.sign());
        return "WECHATPAY2-SHA256-RSA2048 mchid=\"" + mchId + "\",nonce_str=\"" + nonce
                + "\",signature=\"" + sign + "\",timestamp=\"" + timestamp + "\",serial_no=\"" + serialNo + "\"";
    }

    static PrivateKey loadPrivateKey(String pem) throws Exception {
        String normalized = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
        byte[] der = Base64.getDecoder().decode(normalized);
        return java.security.KeyFactory.getInstance("RSA")
                .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(der));
    }

    private static ChannelState mapTradeState(String state) {
        return switch (state) {
            case "SUCCESS" -> ChannelState.SUCCESS;
            case "CLOSED", "REVOKED", "PAYERROR" -> ChannelState.FAILED;
            case "NOTPAY", "USERPAYING", "REFUND" -> ChannelState.PROCESSING;
            default -> ChannelState.UNKNOWN;
        };
    }

    private void requireReady() {
        if (!ready()) {
            throw new AdapterNotReadyException(channelCode() + ": missing credentials");
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
