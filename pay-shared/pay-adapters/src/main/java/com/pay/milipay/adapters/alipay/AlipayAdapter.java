package com.pay.milipay.adapters.alipay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.spi.ChannelApiLogBridge;
import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.kernel.money.MoneyUnitConverter;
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

    /** apiPaths 为场景 -> 渠道 API 方法名，由 channel_api_config 注入，不在适配器内硬编码。 */
    public record Config(Mode mode, String appId, String privateKeyPem, String alipayPublicKeyPem,
                         String gateway, Map<String, String> apiPaths, String appAuthToken,
                         String signMode, String appCertSn, String rootCertSn,
                         String alipayPublicCertPem, boolean partnerMode) {

        /** 公钥模式：只配支付宝公钥，不带证书 SN（默认，兼容存量）。 */
        public static final String SIGN_MODE_PUBLIC_KEY = "PUBLIC_KEY";
        /** 公钥证书模式：请求带 app_cert_sn/alipay_root_cert_sn，用支付宝公钥证书验签。 */
        public static final String SIGN_MODE_PUBLIC_CERT = "PUBLIC_CERT";

        public Config {
            apiPaths = apiPaths == null ? Map.of() : Map.copyOf(apiPaths);
            signMode = signMode == null || signMode.isBlank()
                    ? SIGN_MODE_PUBLIC_KEY : signMode.trim().toUpperCase();
        }

        /** 兼容旧装配：无场景配置，真实模式 ready=false。 */
        public Config(Mode mode, String appId, String privateKeyPem, String alipayPublicKeyPem,
                      String gateway) {
            this(mode, appId, privateKeyPem, alipayPublicKeyPem, gateway, Map.of(), null,
                    SIGN_MODE_PUBLIC_KEY, null, null, null, false);
        }

        /** 兼容无授权令牌的直连模式装配。 */
        public Config(Mode mode, String appId, String privateKeyPem, String alipayPublicKeyPem,
                      String gateway, Map<String, String> apiPaths) {
            this(mode, appId, privateKeyPem, alipayPublicKeyPem, gateway, apiPaths, null,
                    SIGN_MODE_PUBLIC_KEY, null, null, null, false);
        }

        /** 兼容 M05 的 ISV 装配：公钥模式。 */
        public Config(Mode mode, String appId, String privateKeyPem, String alipayPublicKeyPem,
                      String gateway, Map<String, String> apiPaths, String appAuthToken) {
            this(mode, appId, privateKeyPem, alipayPublicKeyPem, gateway, apiPaths, appAuthToken,
                    SIGN_MODE_PUBLIC_KEY, null, null, null, false);
        }

        /** 兼容 F16 装配：未声明 partnerMode 视为直连。 */
        public Config(Mode mode, String appId, String privateKeyPem, String alipayPublicKeyPem,
                      String gateway, Map<String, String> apiPaths, String appAuthToken,
                      String signMode, String appCertSn, String rootCertSn,
                      String alipayPublicCertPem) {
            this(mode, appId, privateKeyPem, alipayPublicKeyPem, gateway, apiPaths, appAuthToken,
                    signMode, appCertSn, rootCertSn, alipayPublicCertPem, false);
        }

        /** 是否按公钥证书模式工作。 */
        public boolean certMode() {
            return SIGN_MODE_PUBLIC_CERT.equals(signMode);
        }

        /** F15：ISV 代调用模式（必须带 app_auth_token）。 */
        public boolean isPartnerMode() {
            return partnerMode;
        }

        /** 验签公钥：证书模式用支付宝公钥证书，公钥模式用支付宝公钥。 */
        public String verifyPublicKeyPem() {
            return certMode() ? alipayPublicCertPem : alipayPublicKeyPem;
        }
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
        // M05：只有真实模式才声明退款；分账实现（S11）前不声明 SUPPORT_SPLIT
        Set<String> caps = new java.util.LinkedHashSet<>();
        if (config.mode() != Mode.SIMULATION) {
            caps.add("SUPPORT_REFUND");
        }
        caps.add("SUPPORT_CLOSE");
        caps.add("SUPPORT_NOTIFY");
        return Set.copyOf(caps);
    }

    @Override
    public boolean ready() {
        if (config.mode() == Mode.SIMULATION) {
            return true;
        }
        boolean base = notBlank(config.appId()) && notBlank(config.privateKeyPem())
                && notBlank(config.verifyPublicKeyPem()) && !config.apiPaths().isEmpty();
        if (!config.certMode()) {
            return base;
        }
        // A08：证书模式缺 app_cert_sn/alipay_root_cert_sn 会被网关拒（isv.missing-app-cert-sn），提前拦
        return base && notBlank(config.appCertSn()) && notBlank(config.rootCertSn())
                && notBlank(config.alipayPublicCertPem());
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
        String method = config.apiPaths().get(scene);
        if (method == null || method.isBlank()) {
            return PayResult.of(ChannelState.INTERFACE_ERROR);
        }
        if ("MICROPAY".equals(scene) && !notBlank(command.authCode())) {
            return PayResult.of(ChannelState.INTERFACE_ERROR);
        }
        long startAt = System.currentTimeMillis();
        try {
            Map<String, Object> biz = new LinkedHashMap<>();
            biz.put("out_trade_no", command.payNo());
            // §4.11.6 硬约束：金额只允许 BigDecimal 换算，转换点仅在本适配器层。
            biz.put("total_amount", MoneyUnitConverter.fenToYuan(command.amountFen()));
            biz.put("subject", notBlank(command.subject()) ? command.subject() : scene);
            if (command.notifyUrl() != null) {
                biz.put("notify_url", command.notifyUrl());
            }
            if (command.expireAt() != null) {
                biz.put("time_expire", command.expireAt().format(TS));
            }
            if ("MICROPAY".equals(scene)) {
                biz.put("auth_code", command.authCode());
                biz.put("scene", "bar_code");
            }
            if ("JSAPI".equals(scene)) {
                biz.put("buyer_id", command.openId());
            }
            JsonNode root = call(method, objectMapper.writeValueAsString(biz), command.appAuthToken());
            String code = root.path("code").asText("");
            String tradeNo = root.path("trade_no").asText(null);
            if (!"10000".equals(code)) {
                // F15 阶段 1：令牌/产品未授权类错误按"未知 + 授权配置错误"，不判支付失败
                if (isAuthError(root.path("sub_code").asText("")) || "20001".equals(code)) {
                    audit("PAY/" + scene, startAt, false, code + "/" + root.path("sub_code").asText(""),
                            command.payNo(), snapshot(scene, command.amountFen()));
                    return new PayResult(ChannelState.UNKNOWN,
                            Map.of("reason", "AUTH_TOKEN_INVALID"), tradeNo);
                }
                audit("PAY/" + scene, startAt, false, code,
                        command.payNo(), snapshot(scene, command.amountFen()));
                return PayResult.of("40004".equals(code) ? ChannelState.FAILED
                        : ChannelState.INTERFACE_ERROR);
            }
            PayResult result = switch (scene) {
                case "NATIVE" -> root.hasNonNull("qr_code")
                        ? new PayResult(ChannelState.PROCESSING,
                                Map.of("qr_code", root.path("qr_code").asText()), tradeNo)
                        : PayResult.of(ChannelState.INTERFACE_ERROR);
                case "MICROPAY" -> new PayResult(mapTradeStatus(
                        root.path("trade_status").asText("")), Map.of(), tradeNo,
                        yuanToFenOrNull(root.path("buyer_pay_amount").asText(null)),
                        yuanToFenOrNull(root.path("total_amount").asText(null)));
                case "JSAPI", "APP" -> new PayResult(ChannelState.PROCESSING,
                        Map.of("trade_no", tradeNo == null ? "" : tradeNo), tradeNo);
                // §4.11.3：H5 用 wap.pay、PC 用 page.pay，返回跳转 URL / 表单；
                // 两者不得混用。渠道只给 trade_no 时由前端按场景继续调起。
                case "H5" -> new PayResult(ChannelState.PROCESSING,
                        Map.of("pay_url", root.path("pay_url").asText(""),
                                "form", root.path("form").asText(""),
                                "trade_no", tradeNo == null ? "" : tradeNo), tradeNo);
                case "PAGE" -> new PayResult(ChannelState.PROCESSING,
                        Map.of("form", root.path("form").asText(""),
                                "pay_url", root.path("pay_url").asText(""),
                                "trade_no", tradeNo == null ? "" : tradeNo), tradeNo);
                default -> PayResult.of(ChannelState.INTERFACE_ERROR);
            };
            audit("PAY/" + scene, startAt, isAccepted(result.state()), result.state().name(),
                    command.payNo(), snapshot(scene, command.amountFen()));
            return result;
        } catch (com.pay.milipay.adapters.spi.NotifyVerificationException e) {
            // 应答验签失败：不采信，按未知
            audit("PAY/" + scene, startAt, false, "SIGN_INVALID",
                    command.payNo(), snapshot(scene, command.amountFen()));
            return PayResult.of(ChannelState.UNKNOWN);
        } catch (AdapterNotReadyException e) {
            // F15：缺少 app_auth_token 属装配问题，不吞成 SYSTEM_ERROR
            throw e;
        } catch (Exception e) {
            audit("PAY/" + scene, startAt, false, e.getClass().getSimpleName(),
                    command.payNo(), snapshot(scene, command.amountFen()));
            return PayResult.of(ChannelState.SYSTEM_ERROR);
        }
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
        if (value.contains("PAGE") || value.contains("PC") || value.contains("WEB")) {
            return "PAGE";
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
     * F03 / A11：查单返回 trade_status + total_amount（订单金额）+ buyer_pay_amount（实付）。
     * 金额只在适配器内做元转分；解析失败按 null（不采信金额）。
     */
    @Override
    public QueryResult queryWithResult(QueryCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return new QueryResult(ChannelState.PROCESSING, null, null, null, null);
        }
        requireReady();
        long startAt = System.currentTimeMillis();
        try {
            JsonNode root = call("alipay.trade.query",
                    objectMapper.writeValueAsString(Map.of("out_trade_no", command.payNo())),
                    null, true);
            String code = root.path("code").asText("");
            if (!"10000".equals(code)) {
                ChannelState state = "40004".equals(code)
                        ? ChannelState.UNKNOWN : ChannelState.INTERFACE_ERROR;
                audit("QUERY", startAt, false, code, command.payNo(), null);
                return new QueryResult(state, null, null, null, code);
            }
            String tradeStatus = root.path("trade_status").asText("");
            ChannelState state = mapTradeStatus(tradeStatus);
            audit("QUERY", startAt, isAccepted(state), state.name(), command.payNo(),
                    snapshot(tradeStatus, command.amountFen()));
            return new QueryResult(state,
                    yuanToFenOrNull(root.path("total_amount").asText(null)),
                    yuanToFenOrNull(root.path("buyer_pay_amount").asText(null)),
                    root.path("trade_no").asText(null), tradeStatus);
        } catch (com.pay.milipay.adapters.spi.NotifyVerificationException e) {
            // 查单应答签名被改：按未知，不能当作支付成功或失败
            audit("QUERY", startAt, false, "SIGN_INVALID", command.payNo(), null);
            return new QueryResult(ChannelState.UNKNOWN, null, null, null, null);
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit("QUERY", startAt, false, e.getClass().getSimpleName(), command.payNo(), null);
            return new QueryResult(ChannelState.SYSTEM_ERROR, null, null, null, null);
        }
    }

    @Override
    public boolean simulationMode() {
        return config.mode() == Mode.SIMULATION;
    }

    private static Long yuanToFenOrNull(String yuan) {
        if (yuan == null || yuan.isBlank()) {
            return null;
        }
        try {
            return MoneyUnitConverter.yuanToFenExact(yuan);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public ChannelState refund(RefundCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        long startAt = System.currentTimeMillis();
        try {
            Map<String, Object> biz = new LinkedHashMap<>();
            // A12：out_trade_no / trade_no 二选一，两者同时存在时优先 trade_no。
            if (command.channelOrderNo() != null && !command.channelOrderNo().isBlank()) {
                biz.put("trade_no", command.channelOrderNo());
            } else {
                biz.put("out_trade_no", command.payNo());
            }
            biz.put("refund_amount", MoneyUnitConverter.fenToYuan(command.refundAmountFen()));
            // A12：部分退款必传且重试不变
            biz.put("out_request_no", command.refundNo());
            if (command.reason() != null && !command.reason().isBlank()) {
                biz.put("refund_reason", command.reason());
            }
            JsonNode root = call(apiPath("REFUND", "alipay.trade.refund"),
                    objectMapper.writeValueAsString(biz));
            String code = root.path("code").asText("");
            if (!"10000".equals(code)) {
                if (isAuthError(root.path("sub_code").asText(""))) {
                    audit("REFUND", startAt, false, code + "/" + root.path("sub_code").asText(""),
                            command.refundNo(), snapshot("REFUND", command.refundAmountFen()));
                    return ChannelState.UNKNOWN;
                }
                audit("REFUND", startAt, false, code,
                        command.refundNo(), snapshot("REFUND", command.refundAmountFen()));
                return "40004".equals(code) ? ChannelState.FAILED
                        : ChannelState.INTERFACE_ERROR;
            }
            // A14：fund_change=N 表示资金未变化，需查询判定，不能判成功
            String fundChange = root.path("fund_change").asText("");
            ChannelState state = "Y".equalsIgnoreCase(fundChange)
                    ? ChannelState.SUCCESS : ChannelState.UNKNOWN;
            audit("REFUND", startAt, isAccepted(state), state.name(),
                    command.refundNo(), snapshot("REFUND", command.refundAmountFen()));
            return state;
        } catch (com.pay.milipay.adapters.spi.NotifyVerificationException e) {
            // 退款应答验签失败：按未知，交由查单收敛
            audit("REFUND", startAt, false, "SIGN_INVALID",
                    command.refundNo(), snapshot("REFUND", command.refundAmountFen()));
            return ChannelState.UNKNOWN;
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit("REFUND", startAt, false, e.getClass().getSimpleName(),
                    command.refundNo(), snapshot("REFUND", command.refundAmountFen()));
            return ChannelState.SYSTEM_ERROR;
        }
    }

    /**
     * 退款单查询（A13）：仅 refund_status=REFUND_SUCCESS 判成功；
     * 其余 10000 响应保持处理中；40004 + ACQ.TRADE_NOT_EXIST 按未知。
     */
    @Override
    public ChannelState refundQuery(RefundQueryCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        long startAt = System.currentTimeMillis();
        try {
            Map<String, Object> biz = new LinkedHashMap<>();
            biz.put("out_trade_no", command.payNo());
            biz.put("out_request_no", command.refundNo());
            JsonNode root = call(apiPath("REFUND_QUERY", "alipay.trade.fastpay.refund.query"),
                    objectMapper.writeValueAsString(biz), null, true);
            String code = root.path("code").asText("");
            if (!"10000".equals(code)) {
                String subCode = root.path("sub_code").asText("");
                if ("40004".equals(code) && "ACQ.TRADE_NOT_EXIST".equals(subCode)) {
                    audit("REFUND_QUERY", startAt, false, code + "/" + subCode,
                            command.refundNo(), null);
                    return ChannelState.UNKNOWN;
                }
                audit("REFUND_QUERY", startAt, false, code, command.refundNo(), null);
                return "40004".equals(code) ? ChannelState.UNKNOWN
                        : ChannelState.INTERFACE_ERROR;
            }
            ChannelState state = "REFUND_SUCCESS".equals(root.path("refund_status").asText(""))
                    ? ChannelState.SUCCESS : ChannelState.PROCESSING;
            audit("REFUND_QUERY", startAt, isAccepted(state), state.name(), command.refundNo(), null);
            return state;
        } catch (com.pay.milipay.adapters.spi.NotifyVerificationException e) {
            // 退款查询应答验签失败：按未知
            audit("REFUND_QUERY", startAt, false, "SIGN_INVALID", command.refundNo(), null);
            return ChannelState.UNKNOWN;
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit("REFUND_QUERY", startAt, false, e.getClass().getSimpleName(),
                    command.refundNo(), null);
            return ChannelState.SYSTEM_ERROR;
        }
    }

    private String apiPath(String key, String fallback) {
        String path = config.apiPaths().get(key);
        return path == null || path.isBlank() ? fallback : path;
    }

    /** A18/A19：授权令牌/产品未授权类错误，按"未知 + 配置错误"处理，不判支付失败。 */
    static boolean isAuthError(String subCode) {
        return "aop.invalid-app-auth-token".equals(subCode)
                || "aop.invalid-app-auth-token-no-api".equals(subCode)
                || "aop.app-auth-token-time-out".equals(subCode);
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
        long startAt = System.currentTimeMillis();
        try {
            JsonNode root = call("alipay.trade.close",
                    objectMapper.writeValueAsString(Map.of("out_trade_no", command.payNo())));
            String code = root.path("code").asText("");
            if ("10000".equals(code)) {
                audit("CLOSE", startAt, true, code, command.payNo(), null);
                return ChannelState.SUCCESS;
            }
            audit("CLOSE", startAt, false, code, command.payNo(), null);
            return "40004".equals(code) ? ChannelState.FAILED
                    : ChannelState.INTERFACE_ERROR;
        } catch (com.pay.milipay.adapters.spi.NotifyVerificationException e) {
            // 应答验签失败：不采信，按未知（不判失败，避免误放冻结）
            audit("CLOSE", startAt, false, "SIGN_INVALID", command.payNo(), null);
            return ChannelState.UNKNOWN;
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit("CLOSE", startAt, false, e.getClass().getSimpleName(), command.payNo(), null);
            return ChannelState.SYSTEM_ERROR;
        }
    }
    /**
     * S11 / A15/A16：支付宝撤销 {@code alipay.trade.cancel}。
     *
     * <p>A15：只有支付系统超时或支付结果未知时可撤销；正常支付单要退钱走退款 API。
     * A16：超过 24 小时的订单无法撤销；"不要将撤销接口用于退款业务"。</p>
     *
     * <p>应答语义（A15 已核实）：{@code retry_flag}=是否需要重试撤销；
     * {@code action}=close（交易未支付，触发关闭，无退款）/ refund（交易已支付，
     * 触发退款动作）。撤销 ≠ 退款：action=refund 时资金走退款链路收敛，
     * 撤销本身<b>不判成功</b>，按 UNKNOWN 保持冻结（对齐 S13 微信撤销"不明确不判终态"模式）。
     * retry_flag=Y 按 S13 recall 口径重调，上限 3 次。</p>
     */
    @Override
    public ChannelState reverse(ReverseCommand command) {
        if (config.mode() == Mode.SIMULATION) {
            return ChannelState.PROCESSING;
        }
        requireReady();
        long startAt = System.currentTimeMillis();
        String method = apiPath("REVERSE", "alipay.trade.cancel");
        try {
            String biz = objectMapper.writeValueAsString(Map.of("out_trade_no", command.payNo()));
            for (int attempt = 1; attempt <= 3; attempt++) {
                JsonNode root = call(method, biz);
                String code = root.path("code").asText("");
                if (!"10000".equals(code)) {
                    if (isAuthError(root.path("sub_code").asText(""))) {
                        audit("REVERSE", startAt, false, code + "/" + root.path("sub_code").asText(""),
                                command.payNo(), null);
                        return ChannelState.UNKNOWN;
                    }
                    audit("REVERSE", startAt, false, code, command.payNo(), null);
                    // 40004：业务无法撤销（如交易不存在/状态不支持），明确失败转人工
                    return "40004".equals(code) ? ChannelState.FAILED : ChannelState.INTERFACE_ERROR;
                }
                String retryFlag = root.path("retry_flag").asText("");
                String action = root.path("action").asText("");
                if (!"Y".equalsIgnoreCase(retryFlag)) {
                    ChannelState state = mapCancelAction(action);
                    audit("REVERSE", startAt, isAccepted(state),
                            (action.isBlank() ? "NO_ACTION" : action) + "/" + state.name(),
                            command.payNo(), null);
                    return state;
                }
                // retry_flag=Y：渠道要求稍后重调撤销（上限 3 次）
            }
            audit("REVERSE", startAt, false, "RETRY_FLAG_EXHAUSTED", command.payNo(), null);
            // 重调耗尽仍未拿到明确结果：按未知，保持冻结交查单/人工收敛
            return ChannelState.UNKNOWN;
        } catch (com.pay.milipay.adapters.spi.NotifyVerificationException e) {
            audit("REVERSE", startAt, false, "SIGN_INVALID", command.payNo(), null);
            return ChannelState.UNKNOWN;
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            audit("REVERSE", startAt, false, e.getClass().getSimpleName(), command.payNo(), null);
            return ChannelState.SYSTEM_ERROR;
        }
    }

    /**
     * A15：{@code action} 映射。close=未支付已触发关闭（撤销成功）；
     * refund=已支付转退款（撤销不判成功，保持 UNKNOWN）；空/未知值落 UNKNOWN。
     */
    private static ChannelState mapCancelAction(String action) {
        return switch (action) {
            case "close" -> ChannelState.SUCCESS;
            case "refund" -> ChannelState.UNKNOWN;
            default -> ChannelState.UNKNOWN;
        };
    }

    /** 支付宝异步通知验签：除 sign/sign_type 外按字典序拼接，RSA2 验签（公钥/公钥证书按模式取）。 */
    public boolean verifyNotify(java.util.Map<String, String> params) {
        if (params == null || params.get("sign") == null
                || !notBlank(config.verifyPublicKeyPem())) {
            return false;
        }
        String content = params.entrySet().stream()
                .filter(e -> !"sign".equals(e.getKey()) && !"sign_type".equals(e.getKey()))
                .filter(e -> e.getValue() != null && !e.getValue().isEmpty())
                .sorted(java.util.Map.Entry.comparingByKey())
                .map(e -> e.getKey() + "=" + e.getValue())
                .reduce((a, b) -> a + "&" + b).orElse("");
        return verifyRsa2(content, params.get("sign"));
    }

    /**
     * M04：表单式回调验签（A10 第 4 步由调用方校验 app_id/seller_id）。
     * 验签失败必须抛异常，由回调入口返回 {@code fail}。
     */
    @Override
    public ChannelAdapter.NotifyEvent verifyNotifyForm(Map<String, String> form) {
        if (!verifyNotify(form)) {
            throw new com.pay.milipay.adapters.spi.NotifyVerificationException(
                    "alipay notify sign invalid");
        }
        return new ChannelAdapter.NotifyEvent("ALIPAY", "trade_status_sync", form, null);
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

    /**
     * P1-24 ①（A02/A03 官方核实）：{@code alipay.open.auth.token.app} 应答关键字段。
     *
     * <p>{@code ok=false} 表示网关业务拒绝（如 {@code code=20001}），调用方必须透传为失败，
     * 不得伪造成功；{@code code=SIMULATION} 表示 simulation 模式不触达渠道。</p>
     */
    public record AppTokenExchange(boolean ok, String code, String subCode, String userId,
                                   String authAppId, String appAuthToken, String appRefreshToken,
                                   Long reExpiresIn) {
    }

    /**
     * 用 {@code app_auth_code} 换取应用授权令牌（{@code alipay.open.auth.token.app}，
     * biz_content 为 {@code grant_type=authorization_code + code}，官方示例口径）。
     *
     * <p>A04：{@code app_auth_code} 一次有效、24 小时；换取请求**不带** {@code app_auth_token}；
     * 复用 {@link #call(String, String, String)} 的公共参数组装、RSA2 签名与同步应答验签，
     * 不另写一套。应答解析 {@code user_id/auth_app_id/app_auth_token/app_refresh_token/re_expires_in}。</p>
     *
     * @throws AdapterNotReadyException 平台应用凭证缺失（appId/私钥/验签公钥）
     * @throws IllegalStateException    网关不可达或应答验签失败（不采信，不返回成功）
     */
    public AppTokenExchange exchangeAppToken(String appAuthCode) {
        if (appAuthCode == null || appAuthCode.isBlank()) {
            throw new IllegalArgumentException("app_auth_code required");
        }
        if (config.mode() == Mode.SIMULATION) {
            return new AppTokenExchange(false, "SIMULATION", null, null, null, null, null, null);
        }
        if (!notBlank(config.appId()) || !notBlank(config.privateKeyPem())
                || !notBlank(config.verifyPublicKeyPem())) {
            throw new AdapterNotReadyException(
                    channelCode() + ": missing credentials for token exchange");
        }
        try {
            JsonNode root = call("alipay.open.auth.token.app", objectMapper.writeValueAsString(
                    Map.of("grant_type", "authorization_code", "code", appAuthCode)), null);
            String code = root.path("code").asText("");
            if (!"10000".equals(code)) {
                return new AppTokenExchange(false, code, root.path("sub_code").asText(null),
                        null, null, null, null, null);
            }
            Long reExpiresIn = root.hasNonNull("re_expires_in")
                    ? root.path("re_expires_in").asLong() : null;
            return new AppTokenExchange(true, code, null,
                    root.path("user_id").asText(null), root.path("auth_app_id").asText(null),
                    root.path("app_auth_token").asText(null),
                    root.path("app_refresh_token").asText(null), reExpiresIn);
        } catch (Exception e) {
            throw new IllegalStateException("alipay token exchange failed", e);
        }
    }

    /** 调用渠道 API，返回业务响应节点（去掉外层 sign）。 */
    private JsonNode call(String method, String bizContent) throws Exception {
        return call(method, bizContent, config.appAuthToken());
    }

    /** ISV 代调用入口：授权令牌随请求下发，不落库、不打日志。 */
    private JsonNode call(String method, String bizContent, String appAuthToken) throws Exception {
        return call(method, bizContent, appAuthToken, false);
    }

    /**
     * 调用渠道 API。
     *
     * @param retry 幂等读（查单/退款查询）传 true：网络失败/5xx/429 走指数退避重试
     *              （S11 通用口径）；资金动作一律 false，不得自动重试
     */
    private JsonNode call(String method, String bizContent, String appAuthToken,
                          boolean retry) throws Exception {
        // F15：命令未带令牌时用号源凭证里的令牌，不能静默丢令牌
        String effectiveToken = notBlank(appAuthToken) ? appAuthToken : config.appAuthToken();
        HttpResponse<String> response;
        if (retry) {
            response = com.pay.milipay.adapters.spi.NetworkRetry.attempt("ALIPAY", method, () -> {
                String attemptForm = form(commonParams(method, bizContent, effectiveToken));
                HttpResponse<String> r = sendForm(attemptForm);
                return r.statusCode() >= 500 || r.statusCode() == 429
                        ? com.pay.milipay.adapters.spi.NetworkRetry.Outcome.retry(r)
                        : com.pay.milipay.adapters.spi.NetworkRetry.Outcome.done(r);
            });
        } else {
            response = sendForm(form(commonParams(method, bizContent, effectiveToken)));
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("alipay http " + response.statusCode());
        }
        // §4.11.3 / DEV-27：同步响应必须验签，否则可被中间人伪造"支付成功"。
        if (!verifySyncResponse(response.body(), method)) {
            throw new com.pay.milipay.adapters.spi.NotifyVerificationException(
                    "alipay sync response sign invalid: " + method);
        }
        JsonNode node = objectMapper.readTree(response.body());
        String key = method.replace('.', '_') + "_response";
        JsonNode root = node.path(key);
        return root.isMissingNode() ? (node.elements().hasNext() ? node.elements().next() : node) : root;
    }

    /** 组装 form（每次重试重算 timestamp/nonce/sign）。 */
    private String form(Map<String, String> params) {
        return params.entrySet().stream()
                .map(e -> urlEncode(e.getKey()) + "=" + urlEncode(e.getValue()))
                .reduce((a, b) -> a + "&" + b).orElse("");
    }

    private HttpResponse<String> sendForm(String form) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(config.gateway()))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded;charset=utf-8")
                .header("Accept-Encoding", "identity")
                .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8)).build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    /**
     * 验签支付宝同步响应（§4.11.3 / A07）。
     *
     * <p>签名对象是响应报文里 {@code <method>_response} 这一个节点的**原始 JSON 文本**
     * （官方明示：不得重新序列化后验签，字段顺序与转义变化会导致验签失败），
     * 因此这里用流式解析拿到字符偏移取子串，而不是把 {@link JsonNode} 再写回字符串。</p>
     *
     * <p>证书模式（A06）：先比较响应 {@code alipay_cert_sn} 与本地支付宝公钥证书 SN，
     * 不一致直接失败（提示证书已轮换、需更新凭证），不再继续验签。</p>
     *
     * @param rawBody 渠道原始响应报文
     * @param method  业务方法名，如 {@code alipay.trade.precreate}
     * @return true 表示验签通过；simulation 模式恒为 true（不触达渠道）
     */
    public boolean verifySyncResponse(String rawBody, String method) {
        if (config.mode() == Mode.SIMULATION) {
            return true;
        }
        if (rawBody == null || rawBody.isBlank() || method == null
                || !notBlank(config.verifyPublicKeyPem())) {
            return false;
        }
        try {
            JsonNode node = objectMapper.readTree(rawBody);
            String sign = node.path("sign").asText("");
            if (sign.isBlank()) {
                return false;
            }
            if (config.certMode()) {
                String responseCertSn = node.path("alipay_cert_sn").asText("");
                String localCertSn = com.pay.milipay.crypto.CertSnCalculator
                        .certSn(config.alipayPublicCertPem());
                if (!localCertSn.equals(responseCertSn)) {
                    // 证书 SN 不一致：无法确认应答由当前支付宝公钥证书签名，舍弃该应答并留痕（F16）。
                    ChannelApiLogBridge.post("ALIPAY", "VERIFY_SYNC", 0, false,
                            "CERT_SN_MISMATCH", method, null);
                    return false;
                }
            }
            String content = rawNodeText(rawBody, method.replace('.', '_') + "_response");
            return content != null && verifyRsa2(content, sign);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 取 JSON 中某个字段值的原始文本（含外层花括号），用于按原文验签。
     *
     * <p>不用 {@link JsonNode} 回写：官方要求对响应原文验签，重序列化会改字段顺序与转义。
     * 这里按字符串扫描做括号配对，并跳过字符串字面量里的括号。</p>
     */
    private static String rawNodeText(String rawBody, String field) {
        int keyIdx = rawBody.indexOf("\"" + field + "\"");
        if (keyIdx < 0) {
            return null;
        }
        int start = rawBody.indexOf('{', keyIdx);
        if (start < 0) {
            return null;
        }
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < rawBody.length(); i++) {
            char c = rawBody.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (c == '\\') {
                if (inString) {
                    escaped = true;
                }
                continue;
            }
            if (c == '"') {
                inString = !inString;
                continue;
            }
            if (inString) {
                continue;
            }
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return rawBody.substring(start, i + 1);
                }
            }
        }
        return null;
    }

    /** RSA2 验签；公钥缺失或格式错误返回 false，不抛到调用方。 */
    private boolean verifyRsa2(String content, String sign) {
        String pem = config.verifyPublicKeyPem();
        if (!notBlank(pem)) {
            return false;
        }
        try {
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(loadVerifyKey(pem));
            verifier.update(content.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(java.util.Base64.getDecoder().decode(sign));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 取验签公钥：证书模式传入的是 X.509 证书 PEM，需要先解析证书再取公钥；
     * 公钥模式传入的是 SubjectPublicKeyInfo PEM，直接构造。
     */
    private static java.security.PublicKey loadVerifyKey(String pem) throws Exception {
        if (pem.contains("BEGIN CERTIFICATE")) {
            return java.security.cert.CertificateFactory.getInstance("X.509")
                    .generateCertificate(new java.io.ByteArrayInputStream(
                            pem.getBytes(StandardCharsets.UTF_8)))
                    .getPublicKey();
        }
        return java.security.KeyFactory.getInstance("RSA")
                .generatePublic(new java.security.spec.X509EncodedKeySpec(
                        java.util.Base64.getDecoder().decode(stripPem(pem))));
    }

    private static String stripPem(String pem) {
        return pem.replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "").replaceAll("\\s", "");
    }

    /** 公共参数 + sign；sign 不参与后续签名，但参与本次签名。 */
    private Map<String, String> commonParams(String method, String bizContent) {
        return commonParams(method, bizContent, config.appAuthToken());
    }

    /**
     * 公共参数组装。
     *
     * @param appAuthToken ISV 授权令牌；非空时写入 {@code app_auth_token}（§4.11.3），
     *                     字符串比较在最后一步，保证签名字典序与官方一致
     */
    private Map<String, String> commonParams(String method, String bizContent, String appAuthToken) {
        // F15 阶段 1：服务商代调用必须带 app_auth_token，缺失时请求前拒绝
        if (config.isPartnerMode() && (appAuthToken == null || appAuthToken.isBlank())) {
            throw new AdapterNotReadyException("ALIPAY: app_auth_token required");
        }
        Map<String, String> params = new TreeMap<>();
        params.put("app_id", config.appId());
        params.put("method", method);
        params.put("format", "JSON");
        params.put("charset", "utf-8");
        params.put("sign_type", "RSA2");
        params.put("timestamp", LocalDateTime.now().format(TS));
        params.put("version", "1.0");
        if (config.certMode()) {
            // A05：证书模式待签名串必须包含 app_cert_sn / alipay_root_cert_sn
            params.put("app_cert_sn", config.appCertSn());
            params.put("alipay_root_cert_sn", config.rootCertSn());
        }
        if (appAuthToken != null && !appAuthToken.isBlank()) {
            params.put("app_auth_token", appAuthToken);
        }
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
            // 未知值落未知：不得当成功，也不得当失败（失败会释放冻结）
            default -> ChannelState.UNKNOWN;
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

    /**
     * S09 / §15.6：出站渠道交互日志统一出口。桥未注册（单测/治理域未启用）或写失败
     * 一律降级跳过，不阻断支付主链路；快照只含场景/状态与金额，不含密钥与敏感原文。
     */
    private static void audit(String api, long startAt, boolean success, String resultCode,
                              String refNo, String snapshotJson) {
        ChannelApiLogBridge.post("ALIPAY", api,
                (int) Math.min(System.currentTimeMillis() - startAt, Integer.MAX_VALUE),
                success, resultCode, refNo, snapshotJson);
    }

    /** 脱敏快照：仅场景/状态 + 金额（分），不含令牌、证件号、银行卡号等敏感字段。 */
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
