package com.pay.milipay.common.error;

import java.util.Objects;

/**
 * 业务异常。只表达可预期拒绝，不携带堆栈语义；未预期异常由全局处理器兜底。
 */
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;

    public BizException(ErrorCode errorCode) {
        super(errorCode.message(), null, false, false);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    public BizException(ErrorCode errorCode, String message) {
        super(message, null, false, false);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
