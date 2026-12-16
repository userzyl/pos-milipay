package com.pay.milipay.trade.service;

public interface TradeCallbackService {

    /**
     * 回调收敛（M04：回调入口按号源/订单解析后显式传入租户，避免以平台身份跨租户查单）。
     * 回调元数据（通知号/渠道单号/号源/金额/IP）由 {@code CallbackMetaContext} 绑定，
     * 不改变本接口签名。
     */
    boolean apply(String tenantId, String channel, String eventId, String appId,
                  String outTradeNo, long totalFen, String status);

    /**
     * 验签失败落库（M04）：写一条 {@code verify_result=FAIL} 的回调记录，供告警与人工排查。
     * 不得因落库失败影响对渠道的 401/ fail 应答。
     */
    void recordVerificationFailure(String tenantId, String channel, String eventId, String reason,
                                   String sourceNo);

    /**
     * 回调解密前按全局唯一 pay_no 反查订单租户（M04 受控豁免查询）。
     *
     * @return 订单租户；订单不存在返回 null
     */
    String tenantIdOfPayNo(String payNo);
}
