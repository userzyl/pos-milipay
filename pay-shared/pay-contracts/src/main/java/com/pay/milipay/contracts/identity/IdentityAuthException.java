package com.pay.milipay.contracts.identity;

/**
 * 认证拒绝异常：对外统一映射为 401/403，绝不向客户端暴露账号是否存在。
 */
public class IdentityAuthException extends RuntimeException {

    private final AuthFailure failure;
    private final long retryAfterSeconds;

    public IdentityAuthException(AuthFailure failure) {
        this(failure, 0L);
    }

    public IdentityAuthException(AuthFailure failure, long retryAfterSeconds) {
        super(failure.name(), null, false, false);
        this.failure = failure;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public AuthFailure failure() {
        return failure;
    }

    /** 锁定中剩余秒数（仅 LOCKED 有意义；0 表示需人工解锁或未知）。 */
    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
