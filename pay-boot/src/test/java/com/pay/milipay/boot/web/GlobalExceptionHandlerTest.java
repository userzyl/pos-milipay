package com.pay.milipay.boot.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void clear() {
        TraceContext.clear();
    }

    @Test
    void business_rejection_keeps_code_and_http_status() {
        TraceContext.begin("tr_1", "req_1");
        ResponseEntity<ApiError> response = handler.handleBiz(new BizException(CommonErrorCode.NO_ROUTE));
        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("10500003");
        assertThat(response.getBody().requestId()).isEqualTo("req_1");
        assertThat(response.getBody().retryable()).isTrue();
    }

    @Test
    void unknown_exception_never_leaks_internal_details() {
        ResponseEntity<ApiError> response = handler.handleUnknown(
                new IllegalStateException("jdbc:mysql://secret-host select * from pay_order"));
        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("80500005");
        assertThat(response.getBody().message()).doesNotContain("jdbc");
        assertThat(response.getBody().message()).doesNotContain("pay_order");
        assertThat(response.getBody().requestId()).startsWith("req_");
        assertThat(response.getBody().traceId()).startsWith("tr_");
    }
}
