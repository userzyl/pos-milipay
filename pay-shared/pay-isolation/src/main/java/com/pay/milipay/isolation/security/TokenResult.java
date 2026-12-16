package com.pay.milipay.isolation.security;

import com.pay.milipay.common.error.ErrorCode;

public record TokenResult(boolean valid, ErrorCode errorCode, TokenClaims claims) {

    public static TokenResult ok(TokenClaims claims) {
        return new TokenResult(true, null, claims);
    }

    public static TokenResult fail(ErrorCode errorCode) {
        return new TokenResult(false, errorCode, null);
    }
}
