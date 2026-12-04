package com.pay.milipay.boot.web;

import com.pay.milipay.common.error.ErrorCode;

/**
 * 统一失败信封。HTTP 状态只表达传输语义，业务语义在 code。
 */
public record ApiError(String code, String message, String requestId, boolean retryable,
                       String action, String docUrl, String traceId) {

    public static ApiError of(ErrorCode errorCode, String message, String requestId, String traceId) {
        return new ApiError(errorCode.code(), message, requestId, errorCode.retryable(),
                errorCode.action().name(), errorCode.docUrl(), traceId);
    }

    public static ApiError of(String code, String message, boolean retryable, String action,
                              String requestId, String traceId) {
        return new ApiError(code, message, requestId, retryable, action,
                "https://docs.milipay.example/errors/" + code, traceId);
    }
}
