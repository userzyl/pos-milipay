package com.pay.milipay.govern.service.impl;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.service.LogQueryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-39：日志哈希链定时校验（§15.6.4 防篡改）。
 *
 * <p>WORM / 对象锁属于存储侧能力，代码层无法开启；本任务承担"可发现篡改"的
 * 最小职责：按租户分段校验 op_log 的 prev_hash → curr_hash 链，发现断点即失败（P0 告警）。
 * 存储侧 WORM 仍须在对象存储/归档桶配置，二者缺一不可，不能用本任务替代。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LogChainVerifyJobExecutor implements JobExecutor {

    /** 复用已登记的 ALERT 类任务编码 T-39（日志链校验）。 */
    public static final String CODE = "T-39";
    private static final Logger log = LoggerFactory.getLogger(LogChainVerifyJobExecutor.class);
    /** 平台链的租户键：appendOpLog 对空租户统一落 "0"。 */
    private static final String PLATFORM_CHAIN_TENANT = "0";

    private final LogQueryService logQueryService;

    public LogChainVerifyJobExecutor(LogQueryService logQueryService) {
        this.logQueryService = logQueryService;
    }

    @Override
    public String jobCode() {
        return CODE;
    }

    @Override
    public Result execute(Integer shardNo) {
        try {
            LogQueryService.ChainCheck check =
                    logQueryService.verifyChain(PLATFORM_CHAIN_TENANT, 1, 1000);
            if (check.intact()) {
                return new Result(true, (int) check.checkedCount(), 0,
                        "日志哈希链校验通过，共 " + check.checkedCount() + " 条");
            }
            log.error("op_log chain broken tenant={} logNo={} reason={}", PLATFORM_CHAIN_TENANT,
                    check.brokenAtLogNo(), check.message());
            return new Result(false, (int) check.checkedCount(), 1,
                    "链断裂 log_no=" + check.brokenAtLogNo() + "：" + check.message());
        } catch (RuntimeException e) {
            return new Result(false, 0, 1, "校验异常：" + e.getMessage());
        }
    }
}
