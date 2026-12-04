package com.pay.milipay.isolation.sql;

/**
 * 隔离校验失败。默认按 70300002 同形返回，不暴露资源是否存在。
 */
public class IsolationViolationException extends RuntimeException {

    public static final String ERROR_CODE = "70300002";

    private final String errorCode;

    public IsolationViolationException(String message) {
        this(ERROR_CODE, message);
    }

    public IsolationViolationException(String errorCode, String message) {
        super(message, null, false, false);
        this.errorCode = errorCode;
    }

    public String errorCode() {
        return errorCode;
    }
}
