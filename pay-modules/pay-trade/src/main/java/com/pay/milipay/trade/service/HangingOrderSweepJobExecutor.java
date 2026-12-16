package com.pay.milipay.trade.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.trade.mapper.PayOrderMapper;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-23 挂单/关单巡检（交易类，§9.5 / 25 §2.3）。
 *
 * <p>扫描超过兜底窗口仍为 INIT/PAYING 的挂单，逐笔调用
 * {@link TradeOrderService#close}——close 内部先查渠道，确认未支付才关单，
 * 已支付或状态不明确一律不关（防长款）。单笔失败隔离，不中断其它挂单。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class HangingOrderSweepJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(HangingOrderSweepJobExecutor.class);

    private final PayOrderMapper payOrderMapper;
    private final TradeOrderService tradeOrderService;

    /** 兜底窗口：短于此窗口的挂单交给 T-19 每 5 分钟处理，避免重复。 */
    @Value("${pay.trade.hanging-sweep-minutes:60}")
    private long sweepMinutes = 60L;

    public HangingOrderSweepJobExecutor(PayOrderMapper payOrderMapper,
                                        TradeOrderService tradeOrderService) {
        this.payOrderMapper = payOrderMapper;
        this.tradeOrderService = tradeOrderService;
    }

    @Override
    public String jobCode() {
        return "T-23";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDateTime before = LocalDateTime.now().minusMinutes(Math.max(5, sweepMinutes));
        List<PayOrderPO> hanging;
        try {
            hanging = payOrderMapper.selectHangingExpired(before, 200);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "hanging order query failed: " + e);
        }
        if (hanging.isEmpty()) {
            return new Result(true, 0, 0, "no hanging order expired before " + before);
        }
        int closed = 0;
        int failed = 0;
        for (PayOrderPO po : hanging) {
            try {
                // close 内部先查单：已支付/不明确不关单，不在这里抢跑。
                tradeOrderService.close(po.tenantId, po.payNo);
                closed++;
            } catch (RuntimeException e) {
                failed++;
                log.warn("T-23 hanging close failed tenant={} payNo={} err={}",
                        po.tenantId, po.payNo, e.toString());
            }
        }
        return new Result(failed == 0, closed, failed,
                "hanging=" + hanging.size() + " closed=" + closed + " failed=" + failed);
    }
}
