package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import java.time.LocalDate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * §10.1 每日余额巡检任务（T-BALANCE-PATROL）。
 *
 * <p>每天巡检前一日：期初 + 入账 − 出账 − 冻结 = 期末；不平记录落
 * {@code daily_balance_check}，结算服务据此禁止当日出单。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class DailyBalancePatrolJobExecutor implements JobExecutor {

    private final DailyBalancePatrolService patrolService;

    public DailyBalancePatrolJobExecutor(DailyBalancePatrolService patrolService) {
        this.patrolService = patrolService;
    }

    @Override
    public String jobCode() {
        return "T-BALANCE-PATROL";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDate date = LocalDate.now().minusDays(1);
        int unbalanced = patrolService.patrol(date);
        return new Result(unbalanced == 0, unbalanced, 0,
                "date=" + date + " unbalanced=" + unbalanced);
    }
}
