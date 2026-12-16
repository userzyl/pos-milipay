package com.pay.milipay.trade.controller.dto;

import com.pay.milipay.common.trace.TraceContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

public record UnifiedPayRequest(@NotBlank String outTradeNo,
                                @NotNull @Positive Long amount,
                                @NotBlank String appId) {
}
