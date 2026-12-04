package com.pay.milipay.common.api;

import java.util.Objects;

/**
 * 统一成功信封。
 *
 * <p>序列化由 web 层统一配置为 snake_case，因此 {@code requestId} 输出为 {@code request_id}。</p>
 *
 * @param <T> data 类型
 */
public record Result<T>(String code, String message, String requestId, T data, String traceId) {

    public static final String SUCCESS_CODE = "0";
    public static final String SUCCESS_MESSAGE = "OK";

    public Result {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(message, "message");
    }

    public static <T> Result<T> ok(T data, String requestId, String traceId) {
        return new Result<>(SUCCESS_CODE, SUCCESS_MESSAGE, requestId, data, traceId);
    }

    public static Result<Void> ok(String requestId, String traceId) {
        return new Result<>(SUCCESS_CODE, SUCCESS_MESSAGE, requestId, null, traceId);
    }

    public boolean success() {
        return SUCCESS_CODE.equals(code);
    }
}
