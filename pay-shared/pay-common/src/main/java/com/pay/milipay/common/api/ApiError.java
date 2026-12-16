package com.pay.milipay.common.api;

import com.pay.milipay.common.error.ErrorCode;
import java.util.Map;

/**
 * 统一失败信封。HTTP 状态只表达传输语义，业务语义在 code。
 *
 * <p>F12 P2：锁定响应等场景需要结构化扩展信息（如 {@code data={retry_after_seconds:N}}）；
 * data 为 null 时序列化保持旧七字段信封不变（{@code data:null}，前端按需读取）。</p>
 */
public record ApiError(String code, String message, String requestId, boolean retryable,
                       String action, String docUrl, String traceId, Map<String, Object> data) {

    /** 兼容旧 7 参构造：不带 data（绝大多数错误场景仍走本构造）。 */
    public ApiError(String code, String message, String requestId, boolean retryable,
                    String action, String docUrl, String traceId) {
        this(code, message, requestId, retryable, action, docUrl, traceId, null);
    }

    public static ApiError of(ErrorCode errorCode, String message, String requestId, String traceId) {
        return new ApiError(errorCode.code(), message, requestId, errorCode.retryable(),
                errorCode.action().name(), errorCode.docUrl(), traceId);
    }

    public static ApiError of(String code, String message, boolean retryable, String action,
                              String requestId, String traceId) {
        return new ApiError(code, message, requestId, retryable, action,
                "https://docs.milipay.example/errors/" + code, traceId);
    }

    /** F12 P2：需要结构化扩展信息的错误响应（锁定 retry_after_seconds 等）。 */
    public static ApiError of(ErrorCode errorCode, String message, String requestId,
                              String traceId, Map<String, Object> data) {
        return new ApiError(errorCode.code(), message, requestId, errorCode.retryable(),
                errorCode.action().name(), errorCode.docUrl(), traceId, data);
    }
}
