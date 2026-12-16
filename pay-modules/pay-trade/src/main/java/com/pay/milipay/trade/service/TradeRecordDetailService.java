package com.pay.milipay.trade.service;

import java.util.Map;

/**
 * §9.9.5 交易详情一屏查询。
 *
 * <p>详情由"订单 + 状态轨迹 + 回调记录 + 异常池 + 归属快照"组成。查询放在服务层，
 * 控制器不直接依赖持久层（架构约束：controller 不得依赖 repository / mapper / DO）。</p>
 */
public interface TradeRecordDetailService {

    /**
     * 组装一屏详情。返回结构：
     * {@code order / traces / callbacks / abnormals / attribution}。
     * 订单不存在时由 {@link TradeOrderService} 抛资源不存在。
     */
    Map<String, Object> detail(String tenantId, String payNo);
}
