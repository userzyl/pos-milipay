package com.pay.milipay.identity.service;

import java.util.Optional;

/**
 * 找回密码（§3.11.5 第 634 行）。
 *
 * <p>三步：短信验证码 → 身份复核（平台岗需第二管理员审批）→ 15 分钟一次性重置令牌。
 * 令牌不落明文，只存 SHA-256；明文只在确认响应里出现一次。</p>
 */
public interface PasswordResetService {

    record SendResult(String maskedMobile, Optional<String> devCode) {
    }

    record ConfirmResult(String requestNo, String token, java.time.LocalDateTime expireAt) {
    }

    /** 第一步：校验账号与手机号归属后下发验证码（60s/日 10 条频控）。 */
    SendResult sendCode(String tenantCode, String account, String mobile, String requestIp);

    /**
     * 第二步：校验短信验证码并签发一次性令牌。
     *
     * @param approver 平台岗第二管理员审批人；非平台账号可空
     */
    ConfirmResult confirm(String tenantCode, String account, String approver, String code,
                          String requestIp);

    /** 第三步：凭一次性令牌重置密码并踢下线。 */
    void reset(String token, String newPassword);
}
