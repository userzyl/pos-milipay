package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.settle.mapper.SettleJobMapper;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-07 账户资金巡检（资金类，P0，17T C2 / 25 §6.1#6）。
 *
 * <p>校验 {@code account_balance.balance = available + frozen + in_transit}。
 * 任一账户不平立即落 <b>P0</b> 告警（按账户去重），并按账户写清三列实际值。
 * 只读巡检，不改余额；余额修正只能走新增调整流水。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class AccountBalancePatrolJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(AccountBalancePatrolJobExecutor.class);
    static final String RULE = "ACCOUNT_IDENTITY_BROKEN";

    private final SettleJobMapper jobMapper;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public AccountBalancePatrolJobExecutor(SettleJobMapper jobMapper,
                                           ObjectProvider<AlertApi> alertApiProvider) {
        this.jobMapper = jobMapper;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-07";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<Map<String, Object>> broken;
        try {
            broken = jobMapper.selectUnbalancedAccounts(500);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "account balance patrol query failed: " + e);
        }
        if (broken.isEmpty()) {
            return new Result(true, 0, 0, "all account balances satisfied balance=available+frozen+in_transit");
        }
        int alerted = 0;
        for (Map<String, Object> row : broken) {
            String accountNo = text(row.get("accountNo"));
            log.warn("T-07 account identity broken account={} tenant={} balance={} available={} frozen={} inTransit={}",
                    accountNo, row.get("tenantId"), row.get("balance"), row.get("available"),
                    row.get("frozen"), row.get("inTransit"));
            try {
                AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
                if (accountNo != null && alertApi != null && !alertApi.existsOpen(RULE, accountNo)) {
                    alertApi.raise("P0", RULE, accountNo);
                }
                alerted++;
            } catch (RuntimeException e) {
                log.warn("T-07 P0 alert failed account={} err={}", accountNo, e.toString());
            }
        }
        return new Result(true, broken.size(), 0,
                "unbalanced=" + broken.size() + " p0Alerted=" + alerted);
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
