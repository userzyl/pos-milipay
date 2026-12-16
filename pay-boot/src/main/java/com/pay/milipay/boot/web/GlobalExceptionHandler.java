package com.pay.milipay.boot.web;

import com.pay.milipay.common.api.ApiError;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.error.ErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.sql.IsolationViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 统一异常边界。未知异常不返回堆栈、SQL、内部类名。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiError> handleBiz(BizException exception) {
        ErrorCode code = exception.errorCode();
        // 资源不存在/越权统一 404 同形；码位推导对 70300002 会落到 403，单独收敛。
        // 状态机非法转移属业务冲突（02/13 §1.2 类型 2 → 400/409），保留码 10500002，
        // 但 HTTP 统一映射 409，避免客户端把业务拒绝当服务故障重试（B6B-P2-2）。
        int httpStatus;
        if (CommonErrorCode.RESOURCE_NOT_FOUND.code().equals(code.code())) {
            httpStatus = HttpStatus.NOT_FOUND.value();
        } else if (CommonErrorCode.ILLEGAL_STATE_TRANSITION.code().equals(code.code())) {
            httpStatus = HttpStatus.CONFLICT.value();
        } else {
            httpStatus = code.httpStatus();
        }
        return ResponseEntity.status(httpStatus)
                .body(ApiError.of(code, exception.getMessage(), requestId(), traceId()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
        FieldError fieldError = exception.getBindingResult().getFieldError();
        String message = fieldError == null
                ? CommonErrorCode.PARAM_MISSING.message()
                : fieldError.getField() + ": " + fieldError.getDefaultMessage();
        return ResponseEntity.badRequest().body(ApiError.of(
                CommonErrorCode.PARAM_MISSING, message, requestId(), traceId()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(ApiError.of(
                CommonErrorCode.PARAM_MISSING, "请求体格式非法", requestId(), traceId()));
    }

    /** 媒体类型不支持（如向表单回调端点发 JSON）：415，不得落到 500。 */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> handleMediaType(HttpMediaTypeNotSupportedException exception) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(ApiError.of(
                CommonErrorCode.PARAM_INVALID, "不支持的 Content-Type", requestId(), traceId()));
    }

    @ExceptionHandler(IsolationViolationException.class)
    public ResponseEntity<ApiError> handleIsolation(IsolationViolationException exception) {
        log.warn("isolation violation: {}", exception.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of(
                CommonErrorCode.RESOURCE_NOT_FOUND, CommonErrorCode.RESOURCE_NOT_FOUND.message(),
                requestId(), traceId()));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(NoResourceFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of(
                CommonErrorCode.RESOURCE_NOT_FOUND, CommonErrorCode.RESOURCE_NOT_FOUND.message(),
                requestId(), traceId()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnknown(Exception exception) {
        log.error("unhandled exception", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ApiError.of(
                CommonErrorCode.INTERNAL_ERROR, CommonErrorCode.INTERNAL_ERROR.message(),
                requestId(), traceId()));
    }

    private String requestId() {
        String requestId = TraceContext.requestId();
        return requestId == null ? TraceContext.newId("req") : requestId;
    }

    private String traceId() {
        String traceId = TraceContext.traceId();
        return traceId == null ? TraceContext.newId("tr") : traceId;
    }
}
