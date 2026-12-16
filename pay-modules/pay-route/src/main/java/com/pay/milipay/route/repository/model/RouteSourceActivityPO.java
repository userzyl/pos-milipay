package com.pay.milipay.route.repository.model;

/** pay_order 只读投影：自动降级失败率统计只需 source_id / channel_code / status / created_at。 */
@com.baomidou.mybatisplus.annotation.TableName("pay_order")
public class RouteSourceActivityPO {

    /** source_id（号源；直连为空） */
    public String sourceId;

    /** channel_code */
    public String channelCode;
}
