package com.pay.milipay.adapters.spi;

/**
 * 渠道交互日志写出端 SPI（S09 / §15.6 接线批）。
 *
 * <p>为什么放 adapters：适配器在发起真实出站调用（下单/查单/退款/关单）后必须写
 * 渠道交互日志（§15.6.1），但 pay-contracts 依赖 pay-adapters（ChannelAdapter SPI），
 * 适配器不能反向依赖 contracts 的 LogWriteApi。因此这里定义最小写出端口，
 * 由治理域 LogWriteApi 实现方在启动时注册（{@link ChannelApiLogBridge}），
 * 适配器只面向本接口，不产生 adapters → 业务模块依赖。</p>
 */
public interface ChannelApiLogSink {

    /**
     * 写一条出站渠道交互日志。
     *
     * @param channelCode  渠道（WXPAY / ALIPAY）
     * @param api          接口名（如 PAY/JSAPI、QUERY、REFUND）
     * @param costMs       耗时毫秒
     * @param success      业务成败（渠道受理并返回可判读结果为 true）
     * @param resultCode   结果码（渠道 code / HTTP 状态 / 平台状态名）
     * @param refNo        关联业务单号（payNo / refundNo）
     * @param snapshotJson 脱敏快照（不含密钥与敏感原文，§4.11.1）
     */
    void outbound(String channelCode, String api, Integer costMs, boolean success,
                  String resultCode, String refNo, String snapshotJson);
}
