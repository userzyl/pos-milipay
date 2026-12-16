package com.pay.milipay.contracts.channel;

import java.time.LocalDateTime;

/**
 * F15 阶段 2：支付宝授权令牌生命周期（发起、换取/人工登记、刷新、失效、可用性校验）。
 *
 * <p>官方口径：{@code app_auth_token} 永久有效，平台**默认不自动刷新**；
 * 刷新会立即使旧令牌失效，仅允许人工在到期前触发（A02/A04）。</p>
 */
public interface AlipayAuthTokenApi {

    record AuthRequestView(String authRequestNo, String authUrl, LocalDateTime expireAt) {
    }

    record TokenStatus(String mchNo, String sourceNo, String tokenStatus,
                       LocalDateTime reExpiresAt, boolean usable) {
    }

    /** 生成授权请求（授权码一次有效，24 小时）。 */
    AuthRequestView createRequest(String tenantId, String mchNo, String spNo, String sourceNo,
                                  String redirectUri);

    /** 授权回调后登记令牌（人工兜底端点；网关换取成功后的自动登记走 {@link #exchange}）。 */
    void completeRequest(String tenantId, String authRequestNo, String appAuthToken,
                         String appRefreshToken, String authAppId, Long reExpiresInSeconds);

    /**
     * P1-24 ①：官方换取——用 {@code app_auth_code} 调 {@code alipay.open.auth.token.app}
     * 换取令牌并自动登记（复用 {@link #completeRequest} 的落库逻辑，密文入库）。
     *
     * <p>官方口径：biz_content 为 {@code grant_type=authorization_code + code}；应答解析
     * {@code user_id/auth_app_id/app_auth_token/app_refresh_token/re_expires_in}（A02/A03）；
     * {@code app_auth_code} 一次有效、24 小时（A04）。网关错误（如 {@code code=20001}）
     * 透传为失败，不伪造成功、不落 {@code VALID}。</p>
     *
     * <p><b>N7 未核实</b>：授权/解除授权**通知事件**的事件名与验签入口官方未核实，
     * 本契约不含通知监听；待 N7 官方核实后实现（09 §4.1：不得凭记忆写）。</p>
     */
    void exchange(String tenantId, String authRequestNo, String appAuthCode);

    /** 人工刷新：用新令牌替换旧令牌（官方刷新会使旧令牌立即失效）。 */
    void refresh(String tenantId, String mchNo, String channelCode, String sourceNo,
                 String appAuthToken, String appRefreshToken, Long reExpiresInSeconds);

    /** 解除授权后标记失效；只阻断该商户该号源的新交易。 */
    void markRevoked(String tenantId, String mchNo, String channelCode, String sourceNo);

    /** 令牌可用性校验；不可用时抛 {@code MCH_CHANNEL_TOKEN_INVALID}。 */
    void assertUsable(String tenantId, String mchNo, String channelCode, String sourceNo);

    /** 查询令牌状态（只返回状态与到期时间，不返回令牌本体）。 */
    TokenStatus status(String tenantId, String mchNo, String channelCode, String sourceNo);

    String CONTRACT_VERSION = "v1";
}
