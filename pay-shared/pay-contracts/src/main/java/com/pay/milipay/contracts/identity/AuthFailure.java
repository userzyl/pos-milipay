package com.pay.milipay.contracts.identity;

public enum AuthFailure {
    BAD_CREDENTIALS,
    DISABLED,
    TENANT_SUSPENDED,
    NOT_FOUND,
    /** 登录失败次数超限，锁定中（携带 retryAfterSeconds）。 */
    LOCKED,
    /** 需要动态口令但未提供/不匹配（F12）。 */
    MFA_REQUIRED,
    /** 动态口令错误或已失效（F12）。 */
    MFA_CODE_INVALID
}
