package com.pay.milipay.contracts.channel;

/**
 * 号源容量预占契约（CHN-03）：下单前 Redis 预占；支付成功后确认并落库用量；
 * 失败/超时释放。确认必须幂等（同一业务单号只累计一次）。
 */
public interface CapacityReservationApi {

    String CONTRACT_VERSION = "v2";

    /** 按号源日额度预占；余额不足或参数非法返回 false。 */
    boolean reserve(String sourceNo, long amountFen, long ttlSeconds);

    /** 释放未消费的预占；返回实际释放金额。 */
    long release(String sourceNo, long amountFen);

    /**
     * 确认消费：同一 bizNo 只累计一次，更新号源已用额度。
     *
     * @param bizNo 业务幂等键（支付单号）
     */
    boolean confirm(String sourceNo, long amountFen, String bizNo);
}
