package com.pay.milipay.trade.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-18 未知态查单（§9.3 / §9.6）。
 *
 * <p>只扫 UNKNOWN 单：这类单渠道可能已受理，必须查单收敛；与 T-22（INIT/PAYING 查单）
 * 分工不同，不能互相替代。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class UnknownTradeQueryJobExecutor implements JobExecutor {

    private final TradeOrderService tradeOrderService;

    public UnknownTradeQueryJobExecutor(TradeOrderService tradeOrderService) {
        this.tradeOrderService = tradeOrderService;
    }

    @Override
    public String jobCode() {
        return "T-18";
    }

    @Override
    public Result execute(Integer shardNo) {
        int converged = tradeOrderService.queryUnknown(LocalDateTime.now().minusMinutes(5));
        return new Result(true, converged, 0, "unknown_converged=" + converged);
    }
}
