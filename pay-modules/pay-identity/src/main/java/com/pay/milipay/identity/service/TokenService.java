package com.pay.milipay.identity.service;

import com.pay.milipay.common.error.ErrorCode;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.isolation.security.TokenResult;

/** 令牌签发/校验服务接口；实现位于 service.impl。 */
public interface TokenService {
    String issue(TokenClaims claims);

    TokenResult validate(String token);

    ErrorCode invalidCode();
}
