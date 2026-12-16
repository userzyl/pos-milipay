package com.pay.milipay.govern.service.impl;

import com.pay.milipay.contracts.govern.JobExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * OPS-01：未实现执行器的占位执行器。只登记任务定义时使用，明确返回 NOT_IMPLEMENTED，
 * 不伪造成功，也不处理任何业务数据。执行器补齐后按 jobCode 精确命中，本类不再被调用。
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class PlaceholderJobExecutor implements JobExecutor {

    public static final String CODE = "PLACEHOLDER";
    private static final Logger log = LoggerFactory.getLogger(PlaceholderJobExecutor.class);

    @Override
    public String jobCode() {
        return CODE;
    }

    @Override
    public Result execute(Integer shardNo) {
        return result(CODE);
    }

    /** 以真实 jobCode 记日志与结果，便于控制台识别未实现任务。 */
    public Result execute(String jobCode, Integer shardNo) {
        log.warn("job executor not implemented jobCode={} shard={}", jobCode, shardNo);
        return result(jobCode);
    }

    private static Result result(String jobCode) {
        return new Result(false, 0, 0, "NOT_IMPLEMENTED: " + jobCode);
    }
}
