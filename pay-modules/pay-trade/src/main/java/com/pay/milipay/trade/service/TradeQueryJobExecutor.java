package com.pay.milipay.trade.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 支付超时查单收敛任务（TRD-06 / 需求 §9.3、§9.6）。
 *
 * <p>扫描超期未终态订单逐笔查渠道；仅当渠道明确成功/失败才推进状态，
 * 未知/处理中保持原状，避免“先关后查”造成长款。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class TradeQueryJobExecutor implements JobExecutor {

    private final TradeOrderService tradeOrderService;

    public TradeQueryJobExecutor(TradeOrderService tradeOrderService) {
        this.tradeOrderService = tradeOrderService;
    }

    @Override
    public String jobCode() {
        // 登记表中 T-22 即"支付结果补偿（TRADE，每 5 分钟）"，本执行器正是该职责；
        // 原先的 T-PAY-QUERY 不在登记表，会让 T-22 被误判为"无执行器"而禁用。
        return "T-22";
    }

    @Override
    public Result execute(Integer shardNo) {
        int converged = tradeOrderService.queryPending(LocalDateTime.now().minusMinutes(5));
        return new Result(true, converged, 0, "converged=" + converged);
    }
}
