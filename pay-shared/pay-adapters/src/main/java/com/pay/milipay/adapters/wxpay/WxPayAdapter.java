package com.pay.milipay.adapters.wxpay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.spi.ChannelApiLogBridge;
import com.pay.milipay.adapters.spi.NetworkRetry;
import com.pay.milipay.adapters.wxpay.v2.WxV2Client;
import com.pay.milipay.adapters.wxpay.v2.WxV2MicropayApi;
import com.pay.milipay.adapters.wxpay.v2.WxV2ReverseApi;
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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 微信支付适配器（微信支付 APIv3，02/15）。
 *
 * <p>真实请求按 APIv3 规范：RSA-SHA256 商户私钥签名 Authorization，
 * 请求/响应 JSON，回调解密用 APIv3 密钥 AES-256-GCM（解密方法由回调处理器调用）。
 * 场景接口路径由 channel_api_config 注入（TRD-08），适配器内不硬编码；
 * `mode=simulation` 只返回 PROCESSING，不伪造成功，也不写渠道单号。</p>
 */
public class WxPayAdapter implements ChannelAdapter {

    public enum Mode { SIMULATION, SANDBOX, PROD }

    /** 配置只在构造时注入，不落库、不打日志。apiPaths 为场景 -> 接口路径。 */
    public record Config(Mode mode, String appId, String mchId, String serialNo,
                         String privateKeyPem, String apiV3Key, String baseUrl,
                         Map<String, String> apiPaths, PartnerCredential partner,
                         String platformPublicKeyPem,
                         java.util.function.Supplier<Map<String, String>> platformCertSupplier,
                         String v2ApiKey, String clientCertPem, String v2SignType,
                         String wxPublicKeyId, String h5AppName, String h5AppUrl) {

        public Config {
            apiPaths = apiPaths == null ? Map.of() : Map.copyOf(apiPaths);
        }

        /** 兼容 S13 的 15 参装配：无微信支付公钥 ID（进件加密前）、无 h5_info 配置。 */
        public Config(Mode mode, String appId, String mchId, String serialNo,
                      String privateKeyPem, String apiV3Key, String baseUrl,
                      Map<String, String> apiPaths, PartnerCredential partner,
                      String platformPublicKeyPem,
                      java.util.function.Supplier<Map<String, String>> platformCertSupplier,
                      String v2ApiKey, String clientCertPem, String v2SignType,
                      String wxPublicKeyId) {
            this(mode, appId, mchId, serialNo, privateKeyPem, apiV3Key, baseUrl, apiPaths,
                    partner, platformPublicKeyPem, platformCertSupplier, v2ApiKey, clientCertPem,
                    v2SignType, wxPublicKeyId, null, null);
        }

        /** 兼容 14 参装配：同上，且省略支付公钥 ID。 */
        public Config(Mode mode, String appId, String mchId, String serialNo,
                      String privateKeyPem, String apiV3Key, String baseUrl,
                      Map<String, String> apiPaths, PartnerCredential partner,
                      String platformPublicKeyPem,
                      java.util.function.Supplier<Map<String, String>> platformCertSupplier,
                      String v2ApiKey, String clientCertPem, String v2SignType) {
            this(mode, appId, mchId, serialNo, privateKeyPem, apiV3Key, baseUrl, apiPaths,
                    partner, platformPublicKeyPem, platformCertSupplier, v2ApiKey, clientCertPem,
                    v2SignType, null, null, null);
        }

        /** 兼容 M03/M04 的 11 参装配：无 V2 凭证（S13 前）。 */
        public Config(Mode mode, String appId, String mchId, String serialNo,
                      String privateKeyPem, String apiV3Key, String baseUrl,
                      Map<String, String> apiPaths, PartnerCredential partner,
                      String platformPublicKeyPem,
                      java.util.function.Supplier<Map<String, String>> platformCertSupplier) {
            this(mode, appId, mchId, serialNo, privateKeyPem, apiV3Key, baseUrl, apiPaths,
                    partner, platformPublicKeyPem, platformCertSupplier, null, null, null);
        }

        /** 兼容旧装配：无场景配置，真实模式 ready=false。 */
        public Config(Mode mode, String appId, String mchId, String serialNo,
                      String privateKeyPem, String apiV3Key, String baseUrl) {
            this(mode, appId, mchId, serialNo, privateKeyPem, apiV3Key, baseUrl, Map.of(), null,
                    null, null);
        }

        /** 兼容无服务商凭证的直连模式装配。 */
        public Config(Mode mode, String appId, String mchId, String serialNo,
                      String privateKeyPem, String apiV3Key, String baseUrl,
                      Map<String, String> apiPaths) {
            this(mode, appId, mchId, serialNo, privateKeyPem, apiV3Key, baseUrl, apiPaths, null,
                    null, null);
        }

        /** 兼容 M06 的服务商装配（无支付公钥，验签走平台证书通道）。 */
        public Config(Mode mode, String appId, String mchId, String serialNo,
                      String privateKeyPem, String apiV3Key, String baseUrl,
                      Map<String, String> apiPaths, PartnerCredential partner) {
            this(mode, appId, mchId, serialNo, privateKeyPem, apiV3Key, baseUrl, apiPaths,
                    partner, null, null);
        }

        /** 兼容 M03 初始装配：只注入微信支付公钥，平台证书供应商留待 M04。 */
        public Config(Mode mode, String appId, String mchId, String serialNo,
                      String privateKeyPem, String apiV3Key, String baseUrl,
                      Map<String, String> apiPaths, PartnerCredential partner,
                      String platformPublicKeyPem) {
            this(mode, appId, mchId, serialNo, privateKeyPem, apiV3Key, baseUrl, apiPaths,
                    partner, platformPublicKeyPem, null);
        }

        /** 是否按服务商模式装配：只要注入了 partner 凭证即视为服务商模式意图。 */
        public boolean partnerMode() {
            return partner != null;
        }

        /** 服务商模式字段是否齐备；未注入 partner 视为不适用（返回 true）。 */
        public boolean partnerComplete() {
            return partner == null || partner.complete();
        }
    }

    /**
     * 微信服务商模式凭证（§4.11.2 / §4.11.7 红线 3）。
     *
     * <p>四个字段缺一不可：{@code sp_mchid}（服务商商户号）、{@code sub_mchid}（特约商户号）、
     * {@code sp_appid}（服务商 AppID）、{@code sub_appid}（子商户 AppID，JSAPI 场景必填）。
     * 缺 {@code sub_mchid} 时渠道会直接拒单，因此本地前置拦截。</p>
     */
    public record PartnerCredential(String spMchId, String subMchId, String spAppId,
                                    String subAppId) {

        /** 是否具备发起服务商模式请求的最小字段集。 */
        public boolean complete() {
            return notBlank(spMchId) && notBlank(subMchId) && notBlank(spAppId);
        }
    }

    private final Config config;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).build();
    /** 平台证书缓存（M04）：进程内，TTL 12 小时，不落库。 */
    private static final long CERT_TTL_MILLIS = 12L * 60 * 60 * 1000;
    private static final System.Logger LOG = System.getLogger(WxPayAdapter.class.getName());
    private volatile Map<String, String> cachedCerts = Map.of();
    private volatile long certsCachedAt;

    public WxPayAdapter(Config config) {
        this.config = config;
    }

    @Override
    public String channelCode() {
        return "WXPAY";
    }

    @Override
    public Set<String> capabilities() {
        // M05：只有真实模式才声明退款；S11 分账族（receivers/add、orders、return-orders、
        // 回退查询）已实现，真实模式按"capabilities 与实现一致"声明分账能力
        Set<String> caps = new java.util.LinkedHashSet<>();
        if (config.mode() != Mode.SIMULATION) {
            caps.add("SUPPORT_REFUND");
            caps.add("SUPPORT_SPLIT");
            caps.add("SUPPORT_SPLIT_REVERSE");
        }
        caps.add("SUPPORT_CLOSE");
        caps.add("SUPPORT_NOTIFY");
        // S13：V2 凭证齐备才声明被扫能力，避免"路由认为可被扫、适配器不可用"
        if (v2Ready()) {
            caps.add("SUPPORT_MICROPAY");
        }
        return Set.copyOf(caps);
    }

    @Override
    public boolean ready() {
        if (config.mode() == Mode.SIMULATION) {
            return true;
        }
        boolean base = notBlank(config.appId()) && notBlank(config.mchId()) && notBlank(config.serialNo())
                && notBlank(config.privateKeyPem()) && hasUsablePaths();
        // S13：付款码路径已切到 V2 时，APIv2 密钥与商户 API 证书缺一不可
        if (v2Required() && !v2Ready()) {
            return false;
        }
        // 服务商模式：四个字段缺一不许发起真实请求，避免渠道侧拒单污染成功率。
        return base && config.partnerComplete();
    }

    /** S13：当前配置的付款码路径是否已切到 V2（{@code /pay/micropay}）。 */
    private boolean v2Required() {
        String micropayPath = config.apiPaths().get("MICROPAY");
        return micropayPath != null && micropayPath.startsWith("/pay/micropay");
    }

    /** S13：V2 凭证是否齐备（APIv2 密钥 32 字节 + 商户 API 证书 PEM）。 */
    private boolean v2Ready() {
        return notBlank(config.v2ApiKey())
                && config.v2ApiKey().getBytes(StandardCharsets.UTF_8).length == 32
                && notBlank(config.clientCertPem()) && notBlank(config.privateKeyPem());
    }

    /** 服务商模式下必须存在 parter 路径，且路径必须以 /v3/pay/partner/ 开头（红线 3）。 */
    private boolean hasUsablePaths() {
        if (config.apiPaths().isEmpty()) {
            return false;
        }
        if (!config.partnerMode()) {
            return true;
        }
        return config.apiPaths().values().stream().anyMatch(p -> p != null && p.startsWith("/v3/pay/partner/"));
    }

    @Override
    public ChannelState pay(PayCommand command) {
        return payWithResult(command).state();
    }

    @Override
    public PayResult payWithResult(PayCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return PayResult.of(ChannelState.PROCESSING);
        }
        requireReady();
        String scene = normalizeScene(command.scene(), command.payMode());
        // S13：付款码走 V2 /pay/micropay（XML + APIv2 密钥签名），不再走 APIv3 JSON
        if ("MICROPAY".equals(scene) && v2Required()) {
            return micropay(command);
        }
        String path = config.apiPaths().get(scene);
        if (!notBlank(path)) {
            return PayResult.of(ChannelState.INTERFACE_ERROR);
        }
        if ("MICROPAY".equals(scene) && !notBlank(command.authCode())) {
            return PayResult.of(ChannelState.INTERFACE_ERROR);
        }
        if ("JSAPI".equals(scene) && !notBlank(command.openId())) {
            return PayResult.of(ChannelState.INTERFACE_ERROR);
        }
        // §4.11.2 / §4.11.7 红线 13：H5 必须带真实客户端 IP，且禁回环/内网/出口 IP。
        if ("H5".equals(scene) && !ClientIpRules.isAcceptable(command.clientIp())) {
            return PayResult.of(ChannelState.INTERFACE_ERROR);
        }
        if (config.partnerMode() && !path.startsWith("/v3/pay/partner/")) {
            // 服务商模式走了直连路径 = 用错凭证，必须拒绝而不是静默降级
            return PayResult.of(ChannelState.INTERFACE_ERROR);
        }
        long startAt = System.currentTimeMillis();
        try {
            String body = objectMapper.writeValueAsString(payload(scene, command));
            HttpResponse<String> response = httpClient.send(
                    request("POST", path, body), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200 && response.statusCode() != 201) {
                // S09 / §15.6：出站渠道交互日志（失败也记录；桥未注册或写失败自动降级）
                audit("PAY/" + scene, startAt, false, "HTTP_" + response.statusCode(),
                        command.payNo(), snapshot(scene, command.amountFen()));
                return PayResult.of(response.statusCode() >= 500
                        ? ChannelState.SYSTEM_ERROR : ChannelState.INTERFACE_ERROR);
            }
            // M03 / W15：应答验签失败按未知，舍弃该应答
            if (!verifySignedResponse(response)) {
                audit("PAY/" + scene, startAt, false, "SIGN_INVALID",
                        command.payNo(), snapshot(scene, command.amountFen()));
                return PayResult.of(ChannelState.UNKNOWN);
            }
            PayResult result = parsePayResult(scene, command, response.body());
            audit("PAY/" + scene, startAt, isAccepted(result.state()), result.state().name(),
                    command.payNo(), snapshot(scene, command.amountFen()));
            return result;
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit("PAY/" + scene, startAt, false, e.getClass().getSimpleName(),
                    command.payNo(), snapshot(scene, command.amountFen()));
            return PayResult.of(ChannelState.SYSTEM_ERROR);
        }
    }

    /** S13：付款码同步扣款（V2）。{@code spbill_create_ip} 由 trade 层传入服务器出口 IP，
     * 不是用户 IP（V201 原文："调用微信支付API的机器IP"）。
     */
    private PayResult micropay(PayCommand command) {
        long startAt = System.currentTimeMillis();
        WxV2MicropayApi api = new WxV2MicropayApi(v2Client(),
                config.apiPaths().get("MICROPAY"), v2AppId(), v2MchId(),
                config.partnerMode() ? config.partner().subAppId() : null,
                config.partnerMode() ? config.partner().subMchId() : null,
                config.partnerMode());
        try {
            WxV2MicropayApi.Result result = api.micropay(command, command.clientIp());
            audit("PAY/MICROPAY", startAt, isAccepted(result.state()), result.state().name(),
                    command.payNo(), snapshot(command.scene(), command.amountFen()));
            return new PayResult(result.state(), Map.of(), result.channelOrderNo(),
                    result.payerAmountFen(), result.orderAmountFen());
        } catch (IllegalArgumentException e) {
            // 付款码缺失/服务器 IP 非法：请求前拒绝，不触达渠道
            audit("PAY/MICROPAY", startAt, false, "PRE_CHECK_REJECTED",
                    command.payNo(), snapshot(command.scene(), command.amountFen()));
            return PayResult.of(ChannelState.INTERFACE_ERROR);
        }
    }

    /**
     * S13：撤销（仅"查单结果不明确"时使用，7 天内有效）。V2 凭证未配置时返回 UNKNOWN，
     * 调用方按 SPI 契约回退关单或转人工。
     */
    @Override
    public ChannelState reverse(ReverseCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        if (!v2Ready()) {
            return ChannelState.UNKNOWN;
        }
        WxV2ReverseApi api = new WxV2ReverseApi(v2Client(),
                config.apiPaths().get("REVERSE"), v2AppId(), v2MchId(),
                config.partnerMode() ? config.partner().subAppId() : null,
                config.partnerMode() ? config.partner().subMchId() : null,
                config.partnerMode());
        long startAt = System.currentTimeMillis();
        try {
            // 15 秒闸门需要下单时刻，由 trade 层在调用前用订单创建时间判定
            ChannelState state = api.reverse(command, null).state();
            audit("REVERSE", startAt, isAccepted(state), state.name(),
                    command.payNo(), null);
            return state;
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (RuntimeException e) {
            audit("REVERSE", startAt, false, e.getClass().getSimpleName(), command.payNo(), null);
            return ChannelState.UNKNOWN;
        }
    }

    private WxV2Client v2Client() {
        return new WxV2Client(new WxV2Client.Config(config.baseUrl(), config.v2ApiKey(),
                config.v2SignType(), config.privateKeyPem(), config.clientCertPem()));
    }

    private String v2AppId() {
        return config.partnerMode() ? config.partner().spAppId() : config.appId();
    }

    private String v2MchId() {
        return config.partnerMode() ? config.partner().spMchId() : config.mchId();
    }

    private Map<String, Object> payload(String scene, PayCommand command) {
        Map<String, Object> payload = new LinkedHashMap<>();
        boolean partner = config.partnerMode();
        // §4.11.2：服务商模式写 sp_mchid/sub_mchid/sp_appid/sub_appid，直连写 appid/mchid。
        if (partner) {
            payload.put("sp_mchid", config.partner().spMchId());
            payload.put("sub_mchid", config.partner().subMchId());
            payload.put("sp_appid", config.partner().spAppId());
            String subAppId = notBlank(command.appId())
                    ? command.appId() : config.partner().subAppId();
            if (notBlank(subAppId)) {
                payload.put("sub_appid", subAppId);
            }
            if ("JSAPI".equals(scene) && !notBlank(subAppId)) {
                // JSAPI 服务商模式缺 sub_appid 渠道必拒，前置暴露为配置错误
                throw new AdapterNotReadyException(channelCode() + ": sub_appid required for partner JSAPI");
            }
        } else {
            // 渠道 appid 取渠道配置；平台开放应用 appId 不能直接当渠道 appid 用。
            payload.put("appid", notBlank(command.appId()) ? command.appId() : config.appId());
            payload.put("mchid", config.mchId());
        }
        payload.put("description", notBlank(command.subject()) ? command.subject() : scene + " order");
        payload.put("out_trade_no", command.payNo());
        payload.put("notify_url", command.notifyUrl());
        payload.put("amount", Map.of("total", command.amountFen(), "currency",
                command.currency() == null ? "CNY" : command.currency()));
        // H5 必带 scene_info.payer_client_ip；只允许可信首跳恢复的地址。
        if ("H5".equals(scene)) {
            // W03：h5_info.type 必填（Wap/iOS/Android），app_name/app_url 选填——
            // 从渠道配置注入，未配置则安全缺省（只保底 type，不伪造应用信息）。
            Map<String, Object> h5Info = new LinkedHashMap<>();
            h5Info.put("type", h5Type(command.payMode()));
            if (notBlank(config.h5AppName())) {
                h5Info.put("app_name", config.h5AppName().trim());
            }
            if (notBlank(config.h5AppUrl())) {
                h5Info.put("app_url", config.h5AppUrl().trim());
            }
            payload.put("scene_info", Map.of(
                    "payer_client_ip", command.clientIp(),
                    "h5_info", h5Info));
        }
        if (command.expireAt() != null) {
            payload.put("time_expire", command.expireAt().atZone(java.time.ZoneId.systemDefault())
                    .format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        }
        if ("MICROPAY".equals(scene)) {
            payload.put("payer", Map.of("auth_code", command.authCode()));
        }
        if ("JSAPI".equals(scene)) {
            // M03 / W01/W02：付款人 openid 必须属于本次下单实际使用的 appid
            String appId = effectiveAppId(command);
            if (notBlank(command.openIdAppId()) && !command.openIdAppId().equals(appId)) {
                throw new AdapterNotReadyException("WXPAY: appid 与 openid 不匹配");
            }
            if (config.partnerMode()) {
                boolean subAppIdInUse = appId != null && appId.equals(config.partner().subAppId());
                payload.put("payer", Map.of(subAppIdInUse ? "sub_openid" : "sp_openid",
                        command.openId()));
            } else {
                payload.put("payer", Map.of("openid", command.openId()));
            }
        }
        return payload;
    }

    private PayResult parsePayResult(String scene, PayCommand command, String body) throws Exception {
        JsonNode node = objectMapper.readTree(body);
        String channelOrderNo = node.path("transaction_id").asText(null);
        return switch (scene) {
            case "NATIVE" -> node.hasNonNull("code_url")
                    ? new PayResult(ChannelState.PROCESSING,
                            Map.of("code_url", node.path("code_url").asText()), channelOrderNo)
                    : PayResult.of(ChannelState.INTERFACE_ERROR);
            case "H5" -> node.hasNonNull("h5_url")
                    ? new PayResult(ChannelState.PROCESSING,
                            Map.of("h5_url", node.path("h5_url").asText()), channelOrderNo)
                    : PayResult.of(ChannelState.INTERFACE_ERROR);
            case "JSAPI" -> prepayResult(node, channelOrderNo, true, effectiveAppId(command));
            case "APP" -> prepayResult(node, channelOrderNo, false, effectiveAppId(command));
            case "MICROPAY" -> new PayResult(
                    mapTradeState(node.path("trade_state").asText("")), Map.of(), channelOrderNo,
                    numberOrNull(node.path("amount").path("payer_total")),
                    numberOrNull(node.path("amount").path("total")));
            default -> PayResult.of(ChannelState.INTERFACE_ERROR);
        };
    }

    private PayResult prepayResult(JsonNode node, String channelOrderNo, boolean jsapi,
                                   String appId) {
        String prepayId = node.path("prepay_id").asText("");
        if (prepayId.isBlank()) {
            return PayResult.of(ChannelState.INTERFACE_ERROR);
        }
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String nonce = UUID.randomUUID().toString().replace("-", "");
        // M03 / W14：partnerId 必须与下单 appId 配套（sub_appid → sub_mchid）
        String partnerId = config.partnerMode()
                ? (appId != null && appId.equals(config.partner().subAppId())
                        ? config.partner().subMchId() : config.partner().spMchId())
                : config.mchId();
        Map<String, String> params = new LinkedHashMap<>();
        try {
            if (jsapi) {
                params.put("appId", appId);
                params.put("timeStamp", timestamp);
                params.put("nonceStr", nonce);
                params.put("package", "prepay_id=" + prepayId);
                params.put("signType", "RSA");
                params.put("paySign", sign(appId + "\n" + timestamp + "\n" + nonce
                        + "\nprepay_id=" + prepayId + "\n"));
            } else {
                params.put("appId", appId);
                params.put("partnerId", partnerId);
                params.put("prepayId", prepayId);
                params.put("package", "Sign=WXPay");
                params.put("nonceStr", nonce);
                params.put("timeStamp", timestamp);
                params.put("sign", sign(appId + "\n" + timestamp + "\n" + nonce
                        + "\n" + prepayId + "\n"));
            }
        } catch (Exception e) {
            return PayResult.of(ChannelState.SYSTEM_ERROR);
        }
        return new PayResult(ChannelState.PROCESSING, params, channelOrderNo);
    }

    /**
     * M03 / W13：本次下单实际使用的 appid（JSAPI 传了 sub_appid 就用它）。
     */
    private String effectiveAppId(PayCommand command) {
        if (!config.partnerMode()) {
            return notBlank(command.appId()) ? command.appId() : config.appId();
        }
        String subAppId = notBlank(command.appId())
                ? command.appId() : config.partner().subAppId();
        return notBlank(subAppId) ? subAppId : config.partner().spAppId();
    }

    private String sign(String message) throws Exception {
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(loadPrivateKey(config.privateKeyPem()));
        signature.update(message.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signature.sign());
    }

    /**
     * W03：{@code h5_info.type} 必填且只允许 Wap/iOS/Android。
     * payMode 只作提示（如 iOS/Android 应用内 H5），无法映射时安全回退 Wap，
     * 不把 MINI_PROGRAM 等非法定值透传给渠道。
     */
    private static String h5Type(String payMode) {
        if (payMode != null) {
            String value = payMode.trim().toUpperCase(java.util.Locale.ROOT);
            if (value.contains("IOS") || value.contains("IPHONE")) {
                return "iOS";
            }
            if (value.contains("ANDROID")) {
                return "Android";
            }
        }
        return "Wap";
    }

    private static String normalizeScene(String scene, String payMode) {
        String value = scene == null ? "" : scene.trim().toUpperCase();
        if (value.contains("MINI") || value.contains("JSAPI")) {
            return "JSAPI";
        }
        if (value.contains("MICRO") || value.contains("BARCODE") || value.contains("SCAN")) {
            return "MICROPAY";
        }
        if (value.contains("H5") || value.contains("WAP")) {
            return "H5";
        }
        if (value.contains("APP")) {
            return "APP";
        }
        if (value.contains("NATIVE") || value.contains("QR")) {
            return "NATIVE";
        }
        if (payMode != null && payMode.toUpperCase().contains("MINI")) {
            return "JSAPI";
        }
        return value;
    }

    @Override
    public ChannelState query(QueryCommand command) {
        return queryWithResult(command).state();
    }

    /**
     * F03 / W06：查单同时取回订单金额与实付金额（amount.total / amount.payer_total）。
     * 渠道未回传金额时字段为 null，由 trade 层按"缺金额不采信"处理（仿真除外）。
     */
    @Override
    public QueryResult queryWithResult(QueryCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return new QueryResult(ChannelState.PROCESSING, null, null, null, null);
        }
        requireReady();
        String path = queryPath(command.payNo());
        long startAt = System.currentTimeMillis();
        try {
            // 幂等 GET 查单：网络失败/5xx/429 走指数退避重试（S11 通用口径）
            HttpResponse<String> response = NetworkRetry.attempt("WXPAY", "QUERY", () -> {
                HttpResponse<String> r = httpClient.send(request("GET", path, ""),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                return r.statusCode() >= 500 || r.statusCode() == 429
                        ? NetworkRetry.Outcome.retry(r) : NetworkRetry.Outcome.done(r);
            });
            if (response.statusCode() == 200) {
                if (!verifySignedResponse(response)) {
                    audit("QUERY", startAt, false, "SIGN_INVALID", command.payNo(), null);
                    return new QueryResult(ChannelState.UNKNOWN, null, null, null, null);
                }
                JsonNode node = objectMapper.readTree(response.body());
                JsonNode amount = node.path("amount");
                String rawStatus = node.path("trade_state").asText("");
                ChannelState state = mapTradeState(rawStatus);
                audit("QUERY", startAt, isAccepted(state), state.name(), command.payNo(),
                        snapshot("QUERY", command.amountFen()));
                return new QueryResult(state,
                        numberOrNull(amount.path("total")),
                        numberOrNull(amount.path("payer_total")),
                        node.path("transaction_id").asText(null), rawStatus);
            }
            audit("QUERY", startAt, false, "HTTP_" + response.statusCode(), command.payNo(), null);
            return new QueryResult(response.statusCode() >= 500
                    ? ChannelState.SYSTEM_ERROR : ChannelState.INTERFACE_ERROR, null, null, null, null);
        } catch (Exception e) {
            audit("QUERY", startAt, false, e.getClass().getSimpleName(), command.payNo(), null);
            return new QueryResult(ChannelState.SYSTEM_ERROR, null, null, null, null);
        }
    }

    @Override
    public boolean simulationMode() {
        return config.mode() == Mode.SIMULATION;
    }

    private static Long numberOrNull(JsonNode node) {
        return node == null || !node.isNumber() ? null : node.asLong();
    }

    @Override
    public ChannelState refund(RefundCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            // 仿真只用于资金链路测试，不触达渠道
            return ChannelState.PROCESSING;
        }
        requireReady();
        // W09：out_refund_no 只允许数字/大小写字母 _-|*@，长度 ≤64
        if (command.refundNo() == null
                || !command.refundNo().matches("^[0-9A-Za-z_\\-\\*\\|@]{1,64}$")) {
            return ChannelState.INTERFACE_ERROR;
        }
        String path = apiPath("REFUND", "/v3/refund/domestic/refunds");
        long startAt = System.currentTimeMillis();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            if (config.partnerMode()) {
                body.put("sub_mchid", config.partner().subMchId());
            }
            // W09：transaction_id 或 out_trade_no 二选一，优先渠道单号。
            if (notBlank(command.channelOrderNo())) {
                body.put("transaction_id", command.channelOrderNo());
            } else {
                body.put("out_trade_no", command.payNo());
            }
            body.put("out_refund_no", command.refundNo());
            if (notBlank(command.reason())) {
                body.put("reason", truncateUtf8(command.reason(), 80));
            }
            Map<String, Object> amount = new LinkedHashMap<>();
            amount.put("refund", command.refundAmountFen());
            amount.put("total", command.totalAmountFen());
            amount.put("currency", "CNY");
            body.put("amount", amount);
            HttpResponse<String> response = httpClient.send(
                    request("POST", path, objectMapper.writeValueAsString(body)),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200 && response.statusCode() != 201) {
                audit("REFUND", startAt, false, "HTTP_" + response.statusCode(),
                        command.refundNo(), snapshot("REFUND", command.refundAmountFen()));
                return response.statusCode() >= 500 ? ChannelState.SYSTEM_ERROR
                        : ChannelState.INTERFACE_ERROR;
            }
            if (!verifySignedResponse(response)) {
                audit("REFUND", startAt, false, "SIGN_INVALID",
                        command.refundNo(), snapshot("REFUND", command.refundAmountFen()));
                return ChannelState.UNKNOWN;
            }
            ChannelState state = mapRefundStatus(
                    objectMapper.readTree(response.body()).path("status").asText(""));
            audit("REFUND", startAt, isAccepted(state), state.name(),
                    command.refundNo(), snapshot("REFUND", command.refundAmountFen()));
            return state;
        } catch (Exception e) {
            audit("REFUND", startAt, false, e.getClass().getSimpleName(),
                    command.refundNo(), snapshot("REFUND", command.refundAmountFen()));
            return ChannelState.SYSTEM_ERROR;
        }
    }

    /**
     * 退款单查询（W10）：GET /v3/refund/domestic/refunds/{out_refund_no}；
     * 服务商模式必须追加 sub_mchid。
     */
    @Override
    public ChannelState refundQuery(RefundQueryCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        String path = apiPath("REFUND_QUERY",
                "/v3/refund/domestic/refunds/{out_refund_no}")
                .replace("{out_refund_no}", command.refundNo());
        if (config.partnerMode()) {
            path = path + (path.contains("?") ? "&" : "?")
                    + "sub_mchid=" + config.partner().subMchId();
        }
        long startAt = System.currentTimeMillis();
        // lambda 捕获要求 effectively final：sub_mchid 追加后固定到 requestPath
        final String requestPath = path;
        try {
            // 幂等 GET 退款查询：网络失败/5xx/429 走指数退避重试（S11 通用口径）
            HttpResponse<String> response = NetworkRetry.attempt("WXPAY", "REFUND_QUERY", () -> {
                HttpResponse<String> r = httpClient.send(request("GET", requestPath, ""),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                return r.statusCode() >= 500 || r.statusCode() == 429
                        ? NetworkRetry.Outcome.retry(r) : NetworkRetry.Outcome.done(r);
            });
            if (response.statusCode() == 200) {
                if (!verifySignedResponse(response)) {
                    audit("REFUND_QUERY", startAt, false, "SIGN_INVALID", command.refundNo(), null);
                    return ChannelState.UNKNOWN;
                }
                ChannelState state = mapRefundStatus(
                        objectMapper.readTree(response.body()).path("status").asText(""));
                audit("REFUND_QUERY", startAt, isAccepted(state), state.name(),
                        command.refundNo(), null);
                return state;
            }
            audit("REFUND_QUERY", startAt, false, "HTTP_" + response.statusCode(),
                    command.refundNo(), null);
            return response.statusCode() >= 500 ? ChannelState.SYSTEM_ERROR
                    : ChannelState.INTERFACE_ERROR;
        } catch (Exception e) {
            audit("REFUND_QUERY", startAt, false, e.getClass().getSimpleName(),
                    command.refundNo(), null);
            return ChannelState.SYSTEM_ERROR;
        }
    }

    /** W09：CLOSED 才是失败；ABNORMAL（原路退款失败）按未知，避免释放冻结。 */
    private static ChannelState mapRefundStatus(String status) {
        return switch (status) {
            case "SUCCESS" -> ChannelState.SUCCESS;
            case "PROCESSING" -> ChannelState.PROCESSING;
            case "CLOSED" -> ChannelState.FAILED;
            default -> ChannelState.UNKNOWN;
        };
    }

    String apiPath(String key, String fallback) {
        String path = config.apiPaths().get(key);
        return path == null || path.isBlank() ? fallback : path;
    }

    private static String truncateUtf8(String value, int maxBytes) {
        if (value == null) {
            return null;
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= maxBytes) {
            return value;
        }
        StringBuilder builder = new StringBuilder();
        int size = 0;
        for (int i = 0; i < value.length(); ) {
            int cp = value.codePointAt(i);
            int len = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (size + len > maxBytes) {
                break;
            }
            builder.appendCodePoint(cp);
            size += len;
            i += Character.charCount(cp);
        }
        return builder.toString();
    }

    /**
     * S11 / W17：微信分账 {@code POST /v3/profitsharing/orders}。
     *
     * <p>与裁决 2 衔接：只认渠道明确 SUCCESS，回退未知一律走 F02 两列口径
     * （reverse_pending + 转人工），不新增状态值。</p>
     *
     * <p>分账单必须在支付单成功后发起：渠道 {@code transaction_id} 由本地查单换取
     * （payNo → transaction_id），查不到渠道单号按 UNKNOWN，不判失败。receivers.type
     * 取值（W17 已核实枚举含 MERCHANT_ID / PERSONAL_OPENID）：纯数字接收方按商户号
     * 处理，其余按 PERSONAL_OPENID。body 其余字段（finish/description 等）按官方
     * 分账接口族口径装配，联调时须对照 W17 全文复核。</p>
     */
    @Override
    public ChannelState split(SplitCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        if (command.splitNo() == null || command.splitNo().isBlank()
                || command.receiverNo() == null || command.receiverNo().isBlank()
                || command.amountFen() <= 0) {
            return ChannelState.INTERFACE_ERROR;
        }
        String transactionId = transactionIdOf(command);
        if (transactionId == null) {
            // 查不到渠道支付单号 = 无法发起分账，按未知（不得伪造失败释放冻结）
            audit("SPLIT", 0L, false, "TRANSACTION_ID_MISSING", command.splitNo(),
                    snapshot("SPLIT", command.amountFen()));
            return ChannelState.UNKNOWN;
        }
        String path = apiPath("SPLIT", "/v3/profitsharing/orders");
        try {
            Map<String, Object> receiver = new LinkedHashMap<>();
            receiver.put("type", merchantReceiver(command.receiverNo())
                    ? "MERCHANT_ID" : "PERSONAL_OPENID");
            receiver.put("receiver_account", command.receiverNo());
            receiver.put("amount", command.amountFen());
            receiver.put("description", "split " + command.payNo());
            Map<String, Object> body = new LinkedHashMap<>();
            if (config.partnerMode()) {
                body.put("sub_mchid", config.partner().subMchId());
            }
            body.put("transaction_id", transactionId);
            body.put("out_order_no", command.splitNo());
            body.put("receivers", List.of(receiver));
            // finish=true：本平台逐份额单接收方发起，分完即结；回退走 return-orders（W17）
            body.put("finish", true);
            return postSplitApi("SPLIT", path, body, command.splitNo(), command.amountFen());
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit("SPLIT", 0L, false, e.getClass().getSimpleName(), command.splitNo(),
                    snapshot("SPLIT", command.amountFen()));
            return ChannelState.SYSTEM_ERROR;
        }
    }

    /**
     * S11 / W17：添加分账接收方 {@code POST /v3/profitsharing/receivers/add}。
     * 已存在关系的重复添加结果以渠道应答为准，本层不判"已添加"。
     */
    @Override
    public ChannelState addSplitReceiver(SplitCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        if (command.receiverNo() == null || command.receiverNo().isBlank()) {
            return ChannelState.INTERFACE_ERROR;
        }
        String path = apiPath("SPLIT_RECEIVER", "/v3/profitsharing/receivers/add");
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            if (config.partnerMode()) {
                body.put("sub_mchid", config.partner().subMchId());
            }
            body.put("type", merchantReceiver(command.receiverNo())
                    ? "MERCHANT_ID" : "PERSONAL_OPENID");
            body.put("account", command.receiverNo());
            return postSplitApi("SPLIT_RECEIVER", path, body, command.receiverNo(), 0L);
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit("SPLIT_RECEIVER", 0L, false, e.getClass().getSimpleName(),
                    command.receiverNo(), null);
            return ChannelState.SYSTEM_ERROR;
        }
    }

    /** S11 / W17：查询分账单 {@code GET /v3/profitsharing/orders/{out_order_no}}。 */
    @Override
    public ChannelState splitQuery(SplitCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        if (command.splitNo() == null || command.splitNo().isBlank()) {
            return ChannelState.INTERFACE_ERROR;
        }
        String transactionId = transactionIdOf(command);
        if (transactionId == null) {
            return ChannelState.UNKNOWN;
        }
        String path = apiPath("SPLIT_QUERY", "/v3/profitsharing/orders/{out_order_no}")
                .replace("{out_order_no}", command.splitNo())
                + "?transaction_id=" + transactionId;
        if (config.partnerMode()) {
            path = path + "&sub_mchid=" + config.partner().subMchId();
        }
        return getSplitApi("SPLIT_QUERY", path, command.splitNo());
    }

    /**
     * S11 / W17：分账回退 {@code POST /v3/profitsharing/return-orders}。
     * out_return_no 由 splitNo 派生（重试必须沿用），回退结果以查询收敛（F02）。
     */
    @Override
    public ChannelState splitReverse(SplitCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        if (command.splitNo() == null || command.splitNo().isBlank()
                || command.amountFen() <= 0) {
            return ChannelState.INTERFACE_ERROR;
        }
        String outReturnNo = returnNoOf(command.splitNo());
        String path = apiPath("SPLIT_REVERSE", "/v3/profitsharing/return-orders");
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            if (config.partnerMode()) {
                body.put("sub_mchid", config.partner().subMchId());
            }
            body.put("out_order_no", command.splitNo());
            body.put("out_return_no", outReturnNo);
            if (merchantReceiver(command.receiverNo())) {
                body.put("return_mchid", command.receiverNo());
            }
            body.put("amount", command.amountFen());
            body.put("description", "return " + command.payNo());
            return postSplitApi("SPLIT_REVERSE", path, body, outReturnNo, command.amountFen());
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit("SPLIT_REVERSE", 0L, false, e.getClass().getSimpleName(), outReturnNo,
                    snapshot("SPLIT_REVERSE", command.amountFen()));
            return ChannelState.SYSTEM_ERROR;
        }
    }

    /**
     * S11 / W17：查询回退结果 {@code GET /v3/profitsharing/return-orders/{out_return_no}}。
     * F02 / 裁决 2：UNKNOWN 保持 reverse_pending，不新增状态值。
     */
    @Override
    public ChannelState splitReverseQuery(SplitCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        if (command.splitNo() == null || command.splitNo().isBlank()) {
            return ChannelState.INTERFACE_ERROR;
        }
        String outReturnNo = returnNoOf(command.splitNo());
        String path = apiPath("SPLIT_REVERSE_QUERY",
                "/v3/profitsharing/return-orders/{out_return_no}")
                .replace("{out_return_no}", outReturnNo);
        if (config.partnerMode()) {
            path = path + "?sub_mchid=" + config.partner().subMchId();
        }
        return getSplitApi("SPLIT_REVERSE_QUERY", path, outReturnNo);
    }

    /** 回退单号：由分账单号派生且稳定，重试不换号（对齐 W09"原单号重试"口径）。 */
    private static String returnNoOf(String splitNo) {
        return "SR" + splitNo;
    }

    /** 接收方类型判定（W17 枚举）：纯数字按商户号 MERCHANT_ID，其余按 PERSONAL_OPENID。 */
    private static boolean merchantReceiver(String receiverNo) {
        return receiverNo != null && receiverNo.matches("[0-9]+");
    }

    /** POST 型分账接口统一出口：验签 + 状态映射 + audit。 */
    private ChannelState postSplitApi(String api, String path, Map<String, Object> body,
                                      String refNo, long amountFen) throws Exception {
        long startAt = System.currentTimeMillis();
        HttpResponse<String> response = httpClient.send(
                request("POST", path, objectMapper.writeValueAsString(body)),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200 && response.statusCode() != 201) {
            audit(api, startAt, false, "HTTP_" + response.statusCode(), refNo,
                    snapshot(api, amountFen));
            return response.statusCode() >= 500 ? ChannelState.SYSTEM_ERROR
                    : ChannelState.INTERFACE_ERROR;
        }
        if (!verifySignedResponse(response)) {
            audit(api, startAt, false, "SIGN_INVALID", refNo, snapshot(api, amountFen));
            return ChannelState.UNKNOWN;
        }
        ChannelState state = mapProfitSharingState(
                objectMapper.readTree(response.body()).path("status").asText(""));
        audit(api, startAt, isAccepted(state), state.name(), refNo, snapshot(api, amountFen));
        return state;
    }

    /** GET 型分账接口统一出口（幂等读，接指数退避重试）。 */
    private ChannelState getSplitApi(String api, String path, String refNo) {
        long startAt = System.currentTimeMillis();
        try {
            HttpResponse<String> response = NetworkRetry.attempt("WXPAY", api, () -> {
                HttpResponse<String> r = httpClient.send(request("GET", path, ""),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                return r.statusCode() >= 500 || r.statusCode() == 429
                        ? NetworkRetry.Outcome.retry(r) : NetworkRetry.Outcome.done(r);
            });
            if (response.statusCode() == 200) {
                if (!verifySignedResponse(response)) {
                    audit(api, startAt, false, "SIGN_INVALID", refNo, null);
                    return ChannelState.UNKNOWN;
                }
                ChannelState state = mapProfitSharingState(
                        objectMapper.readTree(response.body()).path("status").asText(""));
                audit(api, startAt, isAccepted(state), state.name(), refNo, null);
                return state;
            }
            audit(api, startAt, false, "HTTP_" + response.statusCode(), refNo, null);
            return response.statusCode() >= 500 ? ChannelState.SYSTEM_ERROR
                    : ChannelState.INTERFACE_ERROR;
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit(api, startAt, false, e.getClass().getSimpleName(), refNo, null);
            return ChannelState.SYSTEM_ERROR;
        }
    }

    /**
     * 分账/回退状态映射（W17）：SUCCESS / PROCESSING 明确判读，FAILED 明确失败，
     * 其余（含渠道扩展值）落 UNKNOWN，不判成功。
     */
    private static ChannelState mapProfitSharingState(String status) {
        return switch (status) {
            case "SUCCESS" -> ChannelState.SUCCESS;
            case "PROCESSING" -> ChannelState.PROCESSING;
            case "FAILED" -> ChannelState.FAILED;
            default -> ChannelState.UNKNOWN;
        };
    }

    /** 用 payNo 查支付单换取渠道 transaction_id（分账接口必填）；查不到返回 null。 */
    private String transactionIdOf(SplitCommand command) {
        QueryResult result = queryWithResult(new QueryCommand(command.tenantId(), command.payNo(),
                null, command.amountFen()));
        return result.state() == ChannelState.SUCCESS && result.channelOrderNo() != null
                ? result.channelOrderNo() : null;
    }

    @Override
    public ChannelState close(CloseCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        String path = closePath(command.payNo());
        long startAt = System.currentTimeMillis();
        try {
            String body = closeBody();
            HttpResponse<String> response = httpClient.send(request("POST", path, body),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 204 || response.statusCode() == 200) {
                ChannelState state = verifySignedResponse(response) ? ChannelState.SUCCESS
                        : ChannelState.UNKNOWN;
                audit("CLOSE", startAt, isAccepted(state), state.name(), command.payNo(), null);
                return state;
            }
            audit("CLOSE", startAt, false, "HTTP_" + response.statusCode(), command.payNo(), null);
            return response.statusCode() >= 500 ? ChannelState.SYSTEM_ERROR : ChannelState.INTERFACE_ERROR;
        } catch (Exception e) {
            audit("CLOSE", startAt, false, e.getClass().getSimpleName(), command.payNo(), null);
            return ChannelState.SYSTEM_ERROR;
        }
    }

    /**
     * S11 / W19：微信交易账单 {@code GET /v3/bill/tradebill} + {@code download_url} 下载。
     *
     * <p>每日 10 点后生成昨日账单——<b>时点判定归对账调度（S08 簇）</b>，本适配器只做
     * 协议转换，拉不到账单（渠道侧未生成）按异常上抛，由调度按重试策略处理。</p>
     *
     * <p>W15 官方口径："文件/图片下载接口需要跳过验签流程"——{@code download_url}
     * 为带鉴权的一次性地址（5 分钟有效），下载请求不带 Authorization 且不验签。</p>
     *
     * @throws IllegalStateException tradebill 接口不可用（HTTP 非 200/未回 download_url）
     *                               或账单文件下载失败；不返回空文件冒充"已对平"
     */
    @Override
    public BillResult bill(BillCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            throw new AdapterNotReadyException(channelCode() + ": bill not implemented in simulation");
        }
        requireReady();
        // 账单日缺省昨日（渠道按自然日生成昨日账单）
        String billDate = command.billDate() == null
                ? java.time.LocalDate.now().minusDays(1).toString()
                : command.billDate().toString();
        String billType = notBlank(command.billType()) ? command.billType() : "ALL";
        long startAt = System.currentTimeMillis();
        try {
            String path = apiPath("BILL", "/v3/bill/tradebill") + "?bill_date="
                    + urlEncode(billDate) + "&bill_type=" + urlEncode(billType)
                    + "&account_type=RMB";
            HttpResponse<String> response = NetworkRetry.attempt("WXPAY", "BILL", () -> {
                HttpResponse<String> r = httpClient.send(request("GET", path, ""),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                return r.statusCode() >= 500 || r.statusCode() == 429
                        ? NetworkRetry.Outcome.retry(r) : NetworkRetry.Outcome.done(r);
            });
            if (response.statusCode() != 200) {
                audit("BILL", startAt, false, "HTTP_" + response.statusCode(),
                        command.sourceNo(), null);
                throw new IllegalStateException(
                        "wx tradebill not available: HTTP " + response.statusCode()
                                + " billDate=" + billDate);
            }
            if (!verifySignedResponse(response)) {
                audit("BILL", startAt, false, "SIGN_INVALID", command.sourceNo(), null);
                throw new IllegalStateException("wx tradebill signature invalid");
            }
            String downloadUrl = objectMapper.readTree(response.body())
                    .path("download_url").asText("");
            if (!notBlank(downloadUrl)) {
                audit("BILL", startAt, false, "NO_DOWNLOAD_URL", command.sourceNo(), null);
                throw new IllegalStateException("wx tradebill returned no download_url");
            }
            byte[] content = downloadBill(downloadUrl);
            audit("BILL", startAt, true, "DOWNLOADED", command.sourceNo(), null);
            return new BillResult(fileNameOf(downloadUrl, billDate, billType), content);
        } catch (IllegalStateException | AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit("BILL", startAt, false, e.getClass().getSimpleName(), command.sourceNo(), null);
            throw new IllegalStateException("wx tradebill fetch failed", e);
        }
    }

    /** W15：下载账单文件——预签名 URL 直连 GET，跳过验签；幂等读接指数退避。 */
    private byte[] downloadBill(String downloadUrl) throws Exception {
        HttpResponse<byte[]> response = NetworkRetry.attempt("WXPAY", "BILL_DOWNLOAD", () -> {
            HttpResponse<byte[]> r = httpClient.send(
                    HttpRequest.newBuilder(URI.create(downloadUrl))
                            .timeout(Duration.ofSeconds(10))
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            return r.statusCode() >= 500 || r.statusCode() == 429
                    ? NetworkRetry.Outcome.retry(r) : NetworkRetry.Outcome.done(r);
        });
        if (response.statusCode() != 200) {
            throw new IllegalStateException(
                    "wx bill download failed: HTTP " + response.statusCode());
        }
        byte[] body = response.body();
        return body == null ? new byte[0] : body;
    }

    /** 账单文件名：取下载地址末段；取不到时用账单日+类型构造可读名。 */
    private static String fileNameOf(String downloadUrl, String billDate, String billType) {
        String path = URI.create(downloadUrl).getPath();
        if (path != null) {
            String last = path.substring(path.lastIndexOf('/') + 1);
            if (!last.isBlank()) {
                return last;
            }
        }
        return "wxpay-tradebill-" + billDate + "-" + billType;
    }

    private static String urlEncode(String value) {
        return java.net.URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    @Override
    public String probe() {
        if (config.mode() == Mode.SIMULATION) {
            return "SIMULATION";
        }
        requireReady();
        String path = queryPath("PAY_PROBE_NOT_EXIST");
        try {
            HttpResponse<String> response = httpClient.send(request("GET", path, ""),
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

    /**
     * 查单路径：服务商模式必须走 /v3/pay/partner/*，并带 sp_mchid/sub_mchid（P0-01）。
     * 直连模式保持原路径与 mchid 参数不变。
     */
    String queryPath(String payNo) {
        if (config.partnerMode()) {
            return partnerPath("/v3/pay/partner/transactions/out-trade-no/" + payNo
                    + "?sp_mchid=" + config.partner().spMchId()
                    + "&sub_mchid=" + config.partner().subMchId());
        }
        return "/v3/pay/transactions/out-trade-no/" + payNo + "?mchid=" + config.mchId();
    }

    /** 关单路径：服务商模式 /v3/pay/partner/transactions/out-trade-no/{no}/close（P0-01）。 */
    String closePath(String payNo) {
        if (config.partnerMode()) {
            return partnerPath("/v3/pay/partner/transactions/out-trade-no/" + payNo + "/close");
        }
        return "/v3/pay/transactions/out-trade-no/" + payNo + "/close";
    }

    /** 关单 body：服务商模式带 sp_mchid/sub_mchid，直连模式带 mchid（P0-01）。 */
    String closeBody() throws Exception {
        if (config.partnerMode()) {
            return objectMapper.writeValueAsString(Map.of(
                    "sp_mchid", config.partner().spMchId(),
                    "sub_mchid", config.partner().subMchId()));
        }
        return objectMapper.writeValueAsString(Map.of("mchid", config.mchId()));
    }

    /** 服务商模式红线：路径必须以 /v3/pay/partner/ 开头，否则用错凭证必须拒绝。 */
    private String partnerPath(String path) {
        if (config.partnerMode() && !path.startsWith("/v3/pay/partner/")) {
            throw new AdapterNotReadyException(channelCode() + ": partner path required");
        }
        return path;
    }

    /**
     * M03 / W15：验证微信应答签名。签名串 = timestamp\nnonce\nbody\n；
     * Wechatpay-Serial 以 PUB_KEY_ID_ 开头用微信支付公钥，其余按序列号找平台证书（M04 注入）。
     */
    boolean verifySignedResponse(HttpResponse<String> response) {
        if (config.mode() == Mode.SIMULATION) {
            return true;
        }
        String timestamp = header(response, "Wechatpay-Timestamp");
        String nonce = header(response, "Wechatpay-Nonce");
        String signature = header(response, "Wechatpay-Signature");
        String serial = header(response, "Wechatpay-Serial");
        if (!notBlank(timestamp) || !notBlank(nonce) || !notBlank(signature)
                || !notBlank(serial)) {
            return false;
        }
        String publicKeyPem = publicKeyFor(serial);
        if (!notBlank(publicKeyPem)) {
            // 平台证书通道需 M04 注入；未注入即不能采信应答
            return false;
        }
        // W15：签名值为签名验证测试专用前缀时视为正常应答，照常验签
        String signBase64 = signature.startsWith("WECHATPAY/SIGNTEST/")
                ? signature.substring("WECHATPAY/SIGNTEST/".length()) : signature;
        try {
            String body = response.body() == null ? "" : response.body();
            String message = timestamp + "\n" + nonce + "\n" + body + "\n";
            java.security.Signature verifier = java.security.Signature.getInstance("SHA256withRSA");
            verifier.initVerify(loadPublicKey(publicKeyPem));
            verifier.update(message.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(java.util.Base64.getDecoder().decode(signBase64));
        } catch (Exception e) {
            return false;
        }
    }

    /** 按 Wechatpay-Serial 选验签公钥：PUB_KEY_ID_ 走支付公钥，其余按序列号查平台证书。 */
    private String publicKeyFor(String serial) {
        if (serial.startsWith("PUB_KEY_ID_")) {
            return config.platformPublicKeyPem();
        }
        java.util.function.Supplier<Map<String, String>> supplier =
                config.platformCertSupplier();
        Map<String, String> certs = supplier == null ? cachedCerts : supplier.get();
        return certs == null ? null : certs.get(serial);
    }

    /**
     * M04：微信回调验签 + 解密（按号源凭证装配的实例调用）。
     *
     * @param headers 微信回调头（含 Wechatpay-Serial）
     * @param rawBody 原始报文
     */
    public ChannelAdapter.NotifyEvent verifyNotify(Map<String, String> headers, String rawBody) {
        WxCallbackVerifier verifier = new WxCallbackVerifier(config.apiV3Key(),
                config.platformPublicKeyPem(), platformCertificates());
        Map<String, String> data = verifier.verifyAndDecrypt(headers, rawBody);
        return new ChannelAdapter.NotifyEvent("WXPAY", "TRANSACTION", data, rawBody);
    }

    /**
     * M04 / W16：平台证书列表（序列号 → 证书 PEM），进程内缓存 TTL 12 小时，不落库。
     * 拉取失败保留旧缓存并告警，验签回落微信支付公钥通道。
     */
    public synchronized Map<String, String> platformCertificates() {
        long now = System.currentTimeMillis();
        if (!cachedCerts.isEmpty() && now - certsCachedAt < CERT_TTL_MILLIS) {
            return cachedCerts;
        }
        if (config.mode() == Mode.SIMULATION) {
            return cachedCerts;
        }
        try {
            Map<String, String> fresh = downloadPlatformCertificates();
            if (!fresh.isEmpty()) {
                cachedCerts = Map.copyOf(fresh);
                certsCachedAt = now;
            }
            return cachedCerts;
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING,
                    "wechat platform certificates refresh failed: " + e.getMessage());
            return cachedCerts;
        }
    }

    /** W16：GET /v3/certificates，验签后按 APIv3 密钥解密证书。 */
    public Map<String, String> downloadPlatformCertificates() {
        try {
            HttpResponse<String> response = httpClient.send(
                    request("GET", "/v3/certificates", ""),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new IllegalStateException("wechat certificates http " + response.statusCode());
            }
            if (!verifySignedResponse(response)) {
                throw new IllegalStateException("wechat certificates signature invalid");
            }
            JsonNode data = objectMapper.readTree(response.body()).path("data");
            Map<String, String> certs = new java.util.LinkedHashMap<>();
            for (JsonNode item : data) {
                String serial = item.path("serial_no").asText("");
                JsonNode encrypted = item.path("encrypt_certificate");
                if (serial.isBlank() || encrypted.isMissingNode()) {
                    continue;
                }
                certs.put(serial, decryptAesGcm(encrypted.path("ciphertext").asText(""),
                        encrypted.path("nonce").asText(""),
                        encrypted.path("associated_data").asText("")));
            }
            return certs;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("wechat certificates fetch failed", e);
        }
    }

    private String decryptAesGcm(String ciphertext, String nonce, String associatedData)
            throws Exception {
        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE,
                new javax.crypto.spec.SecretKeySpec(
                        config.apiV3Key().getBytes(StandardCharsets.UTF_8), "AES"),
                new javax.crypto.spec.GCMParameterSpec(128,
                        nonce.getBytes(StandardCharsets.UTF_8)));
        if (associatedData != null && !associatedData.isEmpty()) {
            cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
        }
        return new String(cipher.doFinal(java.util.Base64.getDecoder().decode(ciphertext)),
                StandardCharsets.UTF_8);
    }

    private static String header(HttpResponse<String> response, String name) {
        return response.headers().firstValue(name).orElse(null);
    }

    private static java.security.PublicKey loadPublicKey(String pem) throws Exception {
        String normalized = pem.replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "").replaceAll("\\s", "");
        byte[] der = java.util.Base64.getDecoder().decode(normalized);
        return java.security.KeyFactory.getInstance("RSA")
                .generatePublic(new java.security.spec.X509EncodedKeySpec(der));
    }

    HttpRequest request(String method, String path, String body) {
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
     * P-D3：原始字节报文请求（媒体上传 multipart）。签名按原始字节的 ISO-8859-1
     * 一一对应内容计算，避免 UTF-8 重编码改变 multipart 边界与二进制内容。
     */
    HttpRequest requestRaw(String method, String path, byte[] body, String contentType) {
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String nonce = UUID.randomUUID().toString().replace("-", "");
        String signBody = new String(body, StandardCharsets.ISO_8859_1);
        String authorization;
        try {
            authorization = authorization(method, path, signBody, timestamp, nonce, config.mchId(),
                    config.serialNo(), config.privateKeyPem());
        } catch (Exception e) {
            throw new AdapterNotReadyException(channelCode() + ": invalid private key");
        }
        return HttpRequest.newBuilder(URI.create(config.baseUrl() + path))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", authorization)
                .header("Accept", "application/json")
                .header("Accept-Encoding", "identity")
                .header("Content-Type", contentType)
                .method(method, HttpRequest.BodyPublishers.ofByteArray(body))
                .build();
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

    /** S13：V2 双向 TLS 复用同一套商户 API 证书私钥（V209），故对 v2 子包开放。 */
    public static PrivateKey loadPrivateKey(String pem) throws Exception {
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

    /** P-D3：进件提交（applyment4sub），按号源服务商凭证调用。 */
    @Override
    public ApplymentResult submitApplyment(ApplymentCommand command) {
        requireReady();
        return new WxApplymentApi(this).submit(command);
    }

    @Override
    public String uploadApplymentMedia(byte[] file, String filename) {
        requireReady();
        return new WxApplymentApi(this).uploadMedia(file, filename);
    }

    @Override
    public ApplymentResult queryApplyment(ApplymentQueryCommand command) {
        requireReady();
        return new WxApplymentApi(this).query(command);
    }

    /** P-D3：微信支付公钥 ID（进件敏感字段加密的 Wechatpay-Serial）。 */
    String wxPublicKeyId() {
        return config.wxPublicKeyId();
    }

    /** P-D3：微信支付公钥 PEM（敏感字段 RSA-OAEP 加密）。 */
    String encryptionPublicKeyPem() {
        return config.platformPublicKeyPem();
    }

    private void requireReady() {
        if (!ready()) {
            throw new AdapterNotReadyException(channelCode() + ": missing credentials or scene config");
        }
    }

    /**
     * S09 / §15.6：出站渠道交互日志统一出口。桥未注册（单测/治理域未启用）或写失败
     * 一律降级跳过，不阻断支付主链路；快照只含场景与金额，不含密钥与敏感原文。
     */
    private static void audit(String api, long startAt, boolean success, String resultCode,
                              String refNo, String snapshotJson) {
        ChannelApiLogBridge.post("WXPAY", api,
                (int) Math.min(System.currentTimeMillis() - startAt, Integer.MAX_VALUE),
                success, resultCode, refNo, snapshotJson);
    }

    /** 脱敏快照：仅场景 + 金额（分），不含密钥、付款码、openId 等敏感字段。 */
    private static String snapshot(String scene, long amountFen) {
        return "{\"scene\":\"" + scene + "\",\"amountFen\":" + amountFen + "}";
    }

    /** 受理口径：SUCCESS / PROCESSING 视为渠道受理成功（可判读应答），其余为失败/未知。 */
    private static boolean isAccepted(ChannelState state) {
        return state == ChannelState.SUCCESS || state == ChannelState.PROCESSING;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
