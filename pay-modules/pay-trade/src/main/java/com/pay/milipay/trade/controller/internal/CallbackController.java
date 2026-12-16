package com.pay.milipay.trade.controller.internal;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.spi.NotifyVerificationException;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.channel.ChannelAdapterProviderApi;
import com.pay.milipay.contracts.channel.ChannelCredentialApi;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.kernel.money.MoneyUnitConverter;
import com.pay.milipay.trade.service.TradeCallbackService;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 渠道异步回调入口（M04）。
 *
 * <p>回调地址由平台生成并带号源：{@code /v1/callback/{channel}/{sourceNo}}。流程：</p>
 * <ol>
 *   <li>按 sourceNo 取号源归属租户，并用<b>该号源凭证</b>装配适配器（禁止全局单例）；</li>
 *   <li>验签/解密失败 → 401 + {@code callback_record(verify_result=FAIL)}；</li>
 *   <li>校验回调里的商户（微信 sp_mchid/sub_mchid、支付宝 app_id）与本号源凭证一致；</li>
 *   <li>按 pay_no 反查订单租户，切到该租户主体收敛订单。</li>
 * </ol>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class CallbackController {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(CallbackController.class);

    private static final String CHANNEL_WXPAY = "WXPAY";
    private static final String CHANNEL_ALIPAY = "ALIPAY";

    private final ChannelAdapterProviderApi adapterProvider;
    private final ChannelQueryApi channelQueryApi;
    private final ChannelCredentialApi credentialApi;
    private final TradeCallbackService callbackService;
    private final com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi;

    /** S09：日志写入契约（LogWriteApi 基础批）；未装配（单测/治理域未启用）时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public CallbackController(ChannelAdapterProviderApi adapterProvider,
                              ChannelQueryApi channelQueryApi,
                              ChannelCredentialApi credentialApi,
                              TradeCallbackService callbackService) {
        this(adapterProvider, channelQueryApi, credentialApi, callbackService,
                (com.pay.milipay.contracts.channel.ChannelMerchantMappingApi) null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public CallbackController(ChannelAdapterProviderApi adapterProvider,
                              ChannelQueryApi channelQueryApi,
                              ChannelCredentialApi credentialApi,
                              TradeCallbackService callbackService,
                              org.springframework.beans.factory.ObjectProvider<
                                      com.pay.milipay.contracts.channel.ChannelMerchantMappingApi>
                                      mappingApiProvider) {
        this(adapterProvider, channelQueryApi, credentialApi, callbackService,
                mappingApiProvider.getIfAvailable());
    }

    public CallbackController(ChannelAdapterProviderApi adapterProvider,
                              ChannelQueryApi channelQueryApi,
                              ChannelCredentialApi credentialApi,
                              TradeCallbackService callbackService,
                              com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi) {
        this.adapterProvider = adapterProvider;
        this.channelQueryApi = channelQueryApi;
        this.credentialApi = credentialApi;
        this.callbackService = callbackService;
        this.mappingApi = mappingApi;
    }

    @PostMapping(value = "/v1/callback/alipay/{sourceNo}",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<String> alipay(@PathVariable("sourceNo") String sourceNo,
                                         @RequestParam Map<String, String> params) {
        long startAt = System.currentTimeMillis();
        ChannelAdapter adapter;
        String ownerTenantId;
        try {
            ownerTenantId = ownerTenantOf(sourceNo);
            adapter = adapterProvider.resolve(CHANNEL_ALIPAY, ownerTenantId, sourceNo);
            adapter.verifyNotifyForm(params);
        } catch (NotifyVerificationException | IllegalArgumentException e) {
            recordFailure(sourceNo, CHANNEL_ALIPAY, params.get("notify_id"), e.getMessage());
            return ResponseEntity.status(401).body("fail");
        } catch (AdapterNotReadyException e) {
            return ResponseEntity.status(503).body("fail");
        }
        // A10 第 4 步：回调 app_id 必须等于本号源凭证的 app_id
        String expectedAppId = credentialAppId(ownerTenantId, sourceNo);
        if (expectedAppId != null && !expectedAppId.equals(params.get("app_id"))) {
            recordFailure(sourceNo, CHANNEL_ALIPAY, params.get("notify_id"),
                    "APP_ID_MISMATCH");
            return ResponseEntity.status(401).body("fail");
        }
        String outTradeNo = params.getOrDefault("out_trade_no", "");
        String orderTenantId = tenantOfPayNo(outTradeNo, ownerTenantId);
        // M04 P2：支付宝 seller_id（收款 PID）校验——凭证快照无 seller_id 字段，无法从凭证取
        // 期望值；台账（channel_merchant_mapping.channel_merchant_id）登记了该 PID 时，
        // 其归属商户必须与订单租户一致，否则拒绝（防串单回调）。
        String sellerMismatch = alipaySellerMismatch(params.get("seller_id"), orderTenantId);
        if (sellerMismatch != null) {
            recordFailure(sourceNo, CHANNEL_ALIPAY, params.get("notify_id"), sellerMismatch);
            return ResponseEntity.status(401).body("fail");
        }
        String status = switch (params.getOrDefault("trade_status", "")) {
            case "TRADE_SUCCESS", "TRADE_FINISHED" -> "SUCCESS";
            case "TRADE_CLOSED" -> "FAILED";
            default -> "UNKNOWN";
        };
        long fen;
        try {
            fen = MoneyUnitConverter.yuanToFenExact(params.getOrDefault("total_amount", "0"));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body("fail");
        }
        boolean ok = com.pay.milipay.trade.service.CallbackMetaContext.run(
                new com.pay.milipay.trade.service.CallbackMetaContext.Meta(
                        params.get("notify_id"), params.get("trade_no"), sourceNo, outTradeNo,
                        fen, (int) Math.min(System.currentTimeMillis() - startAt, Integer.MAX_VALUE),
                        clientIp()),
                () -> callbackService.apply(orderTenantId, CHANNEL_ALIPAY,
                        params.getOrDefault("notify_id", outTradeNo), params.get("app_id"),
                        outTradeNo, fen, status));
        // §15.6.1：回调落库后写一条 INBOUND 渠道交互日志（验签结果 + 处理结果 + 金额）
        writeInboundLog(CHANNEL_ALIPAY, sourceNo, orderTenantId, outTradeNo, fen, ok, status,
                params.get("notify_id"), params.get("trade_no"), startAt);
        return ok ? ResponseEntity.ok("success") : ResponseEntity.ok("fail");
    }

    @PostMapping("/v1/callback/wxpay/{sourceNo}")
    public ResponseEntity<String> wxpay(@PathVariable("sourceNo") String sourceNo,
                                        @RequestHeader Map<String, String> headers,
                                        @RequestBody(required = false) String body) {
        long startAt = System.currentTimeMillis();
        String raw = body == null ? "" : body;
        ChannelAdapter adapter;
        String ownerTenantId;
        try {
            ownerTenantId = ownerTenantOf(sourceNo);
            adapter = adapterProvider.resolve(CHANNEL_WXPAY, ownerTenantId, sourceNo);
        } catch (AdapterNotReadyException e) {
            return ResponseEntity.status(503).body(failJson("ADAPTER_NOT_READY"));
        }
        if (!(adapter instanceof WxPayAdapter wxAdapter)) {
            return ResponseEntity.status(503).body(failJson("ADAPTER_NOT_READY"));
        }
        ChannelAdapter.NotifyEvent event;
        try {
            event = wxAdapter.verifyNotify(headers, raw);
        } catch (NotifyVerificationException | IllegalArgumentException e) {
            recordFailure(sourceNo, CHANNEL_WXPAY, headerIgnoreCase(headers, "Wechatpay-Nonce"),
                    e.getMessage());
            return ResponseEntity.status(401).body(failJson("SIGN_INVALID"));
        } catch (IllegalStateException e) {
            // 微信支付公钥/平台证书都未就绪：属于装配问题，不应让渠道以为验签通过
            return ResponseEntity.status(503).body(failJson("ADAPTER_NOT_READY"));
        }
        Map<String, String> data = event.attributes();
        ChannelCredentialApi.CredentialSnapshot credential = credential(ownerTenantId, sourceNo);
        String mismatch = merchantMismatch(credential, data);
        if (mismatch != null) {
            recordFailure(sourceNo, CHANNEL_WXPAY, data.get("transaction_id"), mismatch);
            return ResponseEntity.status(401).body(failJson(mismatch));
        }
        String outTradeNo = data.getOrDefault("out_trade_no", "");
        String orderTenantId = tenantOfPayNo(outTradeNo, ownerTenantId);
        // P-D1：台账有该 sub_mchid 时，必须与订单租户（= 商户号）一致
        String ledgerMismatch = ledgerMismatch(data.get("sub_mchid"), orderTenantId);
        if (ledgerMismatch != null) {
            recordFailure(sourceNo, CHANNEL_WXPAY, data.get("transaction_id"), ledgerMismatch);
            return ResponseEntity.status(401).body(failJson(ledgerMismatch));
        }
        String status = switch (data.getOrDefault("trade_state", "")) {
            case "SUCCESS" -> "SUCCESS";
            case "CLOSED", "REVOKED", "PAYERROR" -> "FAILED";
            default -> "UNKNOWN";
        };
        long fen;
        try {
            fen = Long.parseLong(data.getOrDefault("amount_total", "0"));
        } catch (NumberFormatException e) {
            return ResponseEntity.status(400).body(failJson("AMOUNT_INVALID"));
        }
        boolean ok = com.pay.milipay.trade.service.CallbackMetaContext.run(
                new com.pay.milipay.trade.service.CallbackMetaContext.Meta(
                        data.get("transaction_id"), data.get("transaction_id"), sourceNo, outTradeNo,
                        fen, (int) Math.min(System.currentTimeMillis() - startAt, Integer.MAX_VALUE),
                        clientIp()),
                () -> callbackService.apply(orderTenantId, CHANNEL_WXPAY,
                        data.get("transaction_id"), merchantAppId(data), outTradeNo, fen, status));
        writeInboundLog(CHANNEL_WXPAY, sourceNo, orderTenantId, outTradeNo, fen, ok, status,
                data.get("transaction_id"), data.get("transaction_id"), startAt);
        return ok ? ResponseEntity.ok(okJson())
                : ResponseEntity.status(500).body(failJson("PROCESS_FAIL"));
    }

    /** 微信：服务商模式校验 sp_mchid/sub_mchid，直连模式校验 mchid。 */
    private static String merchantMismatch(ChannelCredentialApi.CredentialSnapshot credential,
                                           Map<String, String> data) {
        if (credential == null) {
            return null;
        }
        String spMchId = data.get("sp_mchid");
        if (spMchId != null && !spMchId.isBlank()
                && credential.spMchId() != null && !spMchId.equals(credential.spMchId())) {
            return "SP_MCHID_MISMATCH";
        }
        String subMchId = data.get("sub_mchid");
        if (subMchId != null && !subMchId.isBlank()
                && credential.subMchId() != null && !subMchId.equals(credential.subMchId())) {
            return "SUB_MCHID_MISMATCH";
        }
        String mchId = data.get("mchid");
        if ((spMchId == null || spMchId.isBlank()) && mchId != null && !mchId.isBlank()
                && credential.spMchId() != null && !mchId.equals(credential.spMchId())) {
            return "MCHID_MISMATCH";
        }
        return null;
    }

    /** P-D1：台账里该 sub_mchid 归属的商户必须与订单租户一致；未建档时回落凭证校验。 */
    private String ledgerMismatch(String subMchId, String orderTenantId) {
        if (mappingApi == null || subMchId == null || subMchId.isBlank()
                || orderTenantId == null || orderTenantId.isBlank()) {
            return null;
        }
        return mappingApi.findByChannelMerchantId(CHANNEL_WXPAY, subMchId)
                .map(mapping -> mapping.mchNo().equals(orderTenantId)
                        ? null : "SUB_MCHID_TENANT_MISMATCH")
                .orElse(null);
    }

    /**
     * M04 P2：支付宝 seller_id 与台账（channel_merchant_mapping.channel_merchant_id=PID）比对。
     * seller_id 缺失 / 台账 API 未装配 / 台账未登记该 PID（凭证无 seller_id 可比对）时跳过并 warn，
     * 不因此拒绝回调；登记了 PID 时归属商户必须与订单租户一致。
     */
    private String alipaySellerMismatch(String sellerId, String orderTenantId) {
        if (sellerId == null || sellerId.isBlank() || mappingApi == null) {
            return null;
        }
        return mappingApi.findByChannelMerchantId(CHANNEL_ALIPAY, sellerId)
                .map(mapping -> {
                    if (orderTenantId == null || orderTenantId.isBlank()
                            || !mapping.mchNo().equals(orderTenantId)) {
                        return "SELLER_ID_TENANT_MISMATCH";
                    }
                    return null;
                })
                .orElseGet(() -> {
                    log.warn("alipay seller_id not in mapping ledger, skip seller check seller=****{}",
                            sellerId.length() <= 4 ? sellerId : sellerId.substring(sellerId.length() - 4));
                    return null;
                });
    }

    private static String merchantAppId(Map<String, String> data) {        String subAppId = data.get("sub_appid");
        if (subAppId != null && !subAppId.isBlank()) {
            return subAppId;
        }
        String appId = data.get("appid");
        if (appId != null && !appId.isBlank()) {
            return appId;
        }
        return data.get("sp_appid");
    }

    private String ownerTenantOf(String sourceNo) {
        return channelQueryApi.ownerTenantOf(sourceNo)
                .orElseThrow(() -> new AdapterNotReadyException("号源归属租户未知: " + sourceNo));
    }

    private ChannelCredentialApi.CredentialSnapshot credential(String ownerTenantId,
                                                               String sourceNo) {
        return credentialApi.activeCredential(ownerTenantId, sourceNo).orElse(null);
    }

    private String credentialAppId(String ownerTenantId, String sourceNo) {
        ChannelCredentialApi.CredentialSnapshot snapshot = credential(ownerTenantId, sourceNo);
        return snapshot == null ? null : snapshot.appId();
    }

    /**
     * 订单租户：解密前不知道租户，按 pay_no 受控反查；查不到时回落号源归属租户，
     * 由回调服务记 ORDER_NOT_FOUND 并让渠道重试。
     */
    private String tenantOfPayNo(String payNo, String fallbackTenantId) {
        try {
            String tenantId = callbackService.tenantIdOfPayNo(payNo);
            return tenantId == null || tenantId.isBlank() ? fallbackTenantId : tenantId;
        } catch (RuntimeException e) {
            return fallbackTenantId;
        }
    }

    /**
     * §15.6.1 回调节点留痕：验签通过后按"幂等 → 落库 → 应答"结果写一条 INBOUND 渠道交互日志。
     * 只记脱敏摘要（通知号、渠道单号、金额、验签/处理结果），不落报文原文、密钥或付款人标识。
     */
    private void writeInboundLog(String channel, String sourceNo, String tenantId,
                                 String outTradeNo, long amountFen, boolean ok, String status,
                                 String notifyId, String channelTradeNo, long startAt) {
        com.pay.milipay.contracts.govern.LogWriteApi writer = logWriteApiProvider == null
                ? null : logWriteApiProvider.getIfAvailable();
        if (writer == null) {
            return;
        }
        String snapshot = "{\"notifyId\":\"" + jsonEscape(notifyId) + "\",\"channelTradeNo\":\""
                + jsonEscape(channelTradeNo) + "\",\"amountFen\":" + amountFen
                + ",\"verify\":\"PASS\",\"process\":\"" + (ok ? "SUCCESS" : "FAIL")
                + "\",\"sourceNo\":\"" + jsonEscape(sourceNo) + "\"}";
        writer.appendChannelApiLog(new com.pay.milipay.contracts.govern.LogWriteApi
                .ChannelApiLogEntry(channel, "INBOUND", "NOTIFY",
                (int) Math.min(System.currentTimeMillis() - startAt, Integer.MAX_VALUE), ok,
                ok ? "SUCCESS" : "FAIL", outTradeNo, snapshot, TraceContext.traceId(),
                tenantId, null, null, outTradeNo, null, null, sourceNo, amountFen, true,
                "CALLBACK", status, clientIp(), null, null, null));
    }

    /** 回调入口机房/网关 IP；单测无请求上下文时返回 null，不伪造。 */
    private static String clientIp() {
        org.springframework.web.context.request.RequestAttributes attributes =
                org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attributes instanceof org.springframework.web.context.request.ServletRequestAttributes servlet) {
            return servlet.getRequest().getRemoteAddr();
        }
        return null;
    }

    private static String jsonEscape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private void recordFailure(String sourceNo, String channel, String eventId, String reason) {
        String event = eventId == null || eventId.isBlank()
                ? "SIGFAIL-" + TraceContext.requestId() : eventId;
        String ownerTenantId;
        try {
            ownerTenantId = ownerTenantOf(sourceNo);
        } catch (RuntimeException e) {
            ownerTenantId = "0";
        }
        callbackService.recordVerificationFailure(ownerTenantId, channel, event, reason, sourceNo);
        // S09 / §15.6：验签失败写安全事件（VERIFY_FAIL）+ 渠道交互日志（INBOUND）；
        // 契约未装配跳过、写失败由实现方降级，不改变 401 应答链路。
        com.pay.milipay.contracts.govern.LogWriteApi writer = logWriteApiProvider == null
                ? null : logWriteApiProvider.getIfAvailable();
        if (writer != null) {
            String traceId = TraceContext.traceId();
            writer.appendSecurityEventLog(
                    new com.pay.milipay.contracts.govern.LogWriteApi.SecurityEventLogEntry(
                            "VERIFY_FAIL", "P1", null, ownerTenantId,
                            "回调验签失败：渠道 " + channel + "，号源 " + sourceNo
                                    + "，原因 " + reason, traceId));
            writer.appendChannelApiLog(
                    new com.pay.milipay.contracts.govern.LogWriteApi.ChannelApiLogEntry(
                            channel, "INBOUND", "NOTIFY_VERIFY", null, false, "VERIFY_FAIL",
                            event, "{\"sourceNo\":\"" + jsonEscape(sourceNo)
                                    + "\",\"reason\":\"" + jsonEscape(reason) + "\"}",
                            traceId, ownerTenantId, null, null, null, null, null, sourceNo,
                            null, true, "CALLBACK", "VERIFY_FAIL", clientIp(), null, null,
                            null));
        }
    }

    private static String headerIgnoreCase(Map<String, String> headers, String name) {
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String okJson() {
        return "{\"code\":\"SUCCESS\",\"message\":\"OK\"}";
    }

    private static String failJson(String message) {
        return "{\"code\":\"FAIL\",\"message\":\"" + message + "\"}";
    }
}
