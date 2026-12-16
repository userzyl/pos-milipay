package com.pay.milipay.trade.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-19 超时关单（§9.5 / S06）：先查单、确认渠道未支付再关单，防"长款"。
 *
 * <p>S06 编排（由 {@link TradeOrderService#closeExpired} 统一实现，本执行器与其共用）：
 * 付款码（MICROPAY/BARCODE/SCAN）单复用 {@code close} 内部的 15 秒闸门撤销分支
 * （查单不明确 → 撤销，撤销 ≠ 退款；未满 15 秒等待下一轮），其余单走普通（V3）关单；
 * 关单/撤销失败按 pay_no 计数，≥3 次入 PAY_CLOSE_FAIL 异常池并停止自动重试。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class ExpiredOrderCloseJobExecutor implements JobExecutor {

    private final TradeOrderService tradeOrderService;

    public ExpiredOrderCloseJobExecutor(TradeOrderService tradeOrderService) {
        this.tradeOrderService = tradeOrderService;
    }

    @Override
    public String jobCode() {
        return "T-19";
    }

    @Override
    public Result execute(Integer shardNo) {
        int closed = tradeOrderService.closeExpired(LocalDateTime.now());
        return new Result(true, closed, 0, "expired_closed=" + closed);
    }
}
