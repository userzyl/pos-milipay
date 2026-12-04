package com.pay.milipay.boot.web;

import com.pay.milipay.adapters.alipay.AlipayAdapter;
import com.pay.milipay.adapters.wxpay.WxCallbackVerifier;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.trade.service.TradeCallbackService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 渠道异步回调（P2-07）。支付宝按 RSA2 验签后收敛；微信 APIv3 回调验签/解密待接入，
 * 当前显式返回不支持，避免把未验签报文当成功。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class CallbackController {

    private final AlipayAdapter alipayAdapter;
    private final TradeCallbackService callbackService;
    private final WxCallbackVerifier wxCallbackVerifier;

    public CallbackController(@Qualifier("alipayAdapter") AlipayAdapter alipayAdapter,
                              TradeCallbackService callbackService,
                              WxCallbackVerifier wxCallbackVerifier) {
        this.alipayAdapter = alipayAdapter;
        this.callbackService = callbackService;
        this.wxCallbackVerifier = wxCallbackVerifier;
    }

    @PostMapping(value = "/v1/callback/alipay", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<String> alipay(@RequestParam Map<String, String> params) {
        if (!alipayAdapter.verifyNotify(params)) {
            return ResponseEntity.badRequest().body("failure");
        }
        String status = switch (params.getOrDefault("trade_status", "")) {
            case "TRADE_SUCCESS", "TRADE_FINISHED" -> "SUCCESS";
            case "TRADE_CLOSED" -> "FAILED";
            default -> "UNKNOWN";
        };
        long fen;
        try {
            fen = new BigDecimal(params.getOrDefault("total_amount", "0"))
                    .movePointRight(2).longValueExact();
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body("failure");
        }
        boolean ok = callbackService.apply("ALIPAY", params.getOrDefault("notify_id",
                        params.getOrDefault("out_trade_no", "")),
                params.get("app_id"), params.get("out_trade_no"), fen, status);
        return ok ? ResponseEntity.ok("success") : ResponseEntity.ok("failure");
    }

    @PostMapping("/v1/callback/wxpay")
    public ResponseEntity<String> wxpay(@RequestHeader Map<String, String> headers,
                                        @RequestBody(required = false) String body) {
        try {
            Map<String, String> data = wxCallbackVerifier.verifyAndDecrypt(headers, body == null ? "" : body);
            String status = switch (data.getOrDefault("trade_state", "")) {
                case "SUCCESS" -> "SUCCESS";
                case "CLOSED", "REVOKED", "PAYERROR" -> "FAILED";
                default -> "UNKNOWN";
            };
            long fen = Long.parseLong(data.getOrDefault("amount_total", "0"));
            boolean ok = callbackService.apply("WXPAY", data.get("transaction_id"), data.get("appid"),
                    data.get("out_trade_no"), fen, status);
            return ok ? ResponseEntity.ok("{\"code\":\"SUCCESS\",\"message\":\"OK\"}")
                    : ResponseEntity.status(500).body("{\"code\":\"FAIL\",\"message\":\"PROCESS_FAIL\"}");
        } catch (RuntimeException e) {
            return ResponseEntity.status(401).body("{\"code\":\"FAIL\",\"message\":\"SIGN_INVALID\"}");
        }
    }
}
