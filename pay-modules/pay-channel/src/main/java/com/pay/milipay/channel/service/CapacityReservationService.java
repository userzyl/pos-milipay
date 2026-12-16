package com.pay.milipay.channel.service;

public interface CapacityReservationService {

    public boolean reserve(String sourceNo, long limitFen, long amountFen, long ttlSeconds);
    public long release(String sourceNo, long amountFen);
    /** 确认消费：同一 bizNo 只返回一次 true。 */
    public boolean confirm(String sourceNo, long amountFen, String bizNo);
    /** 当日已用额度（分）；Redis 不可用返回 0。 */
    public long usedToday(String sourceNo);
    public String key(String sourceNo);
}
