package com.pay.milipay.isolation.security;

/** 令牌校验内部契约：实现归身份域，接入层只依赖本接口。 */
public interface TokenVerifier {
    TokenResult validate(String token);
}
