package com.pay.milipay.identity.service;

import com.pay.milipay.identity.*;
import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.Entry;
import java.util.Optional;

public interface SmsAuthService {

    public record SendResult(String maskedMobile, Optional<String> devCode) {
    }
    public SendResult send(String tenantCode, String mobile, Entry entry, String requestIp);
    public AuthUser login(String tenantCode, String mobile, String code, Entry entry);

    /** F12：带客户端 IP 的短信登录（受登录锁定约束）。 */
    default AuthUser login(String tenantCode, String mobile, String code, Entry entry, String clientIp) {
        return login(tenantCode, mobile, code, entry);
    }
}
