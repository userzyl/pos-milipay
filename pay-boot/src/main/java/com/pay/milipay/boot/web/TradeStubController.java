package com.pay.milipay.boot.web;

import com.pay.milipay.common.trace.TraceContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 交易入口占位。P2-07 实现前只保证：参数校验统一、失败信封统一、无半成品落单。
 */
@RestController
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "false", matchIfMissing = true)
public class TradeStubController {

    public record UnifiedPayRequest(@NotBlank String outTradeNo,
                                    @NotNull @Positive Long amount,
                                    @NotBlank String appId) {
    }

    @PostMapping("/v1/pay/unified")
    public ResponseEntity<ApiError> unified(@Valid @RequestBody UnifiedPayRequest request) {
        ApiError body = ApiError.of("80500001", "交易模块尚未实现（P2-07）",
                true, "RETRY", TraceContext.requestId(), TraceContext.traceId());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }
}
