package com.pay.milipay.contracts.identity;

/**
 * 认证拒绝。入口层统一映射为 401/403，不向客户端暴露账号是否存在。
 */
public class IdentityAuthException extends RuntimeException {

    private final AuthFailure failure;

    public IdentityAuthException(AuthFailure failure) {
        super(failure.name(), null, false, false);
        this.failure = failure;
    }

    public AuthFailure failure() {
        return failure;
    }
}
