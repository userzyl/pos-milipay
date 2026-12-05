package com.pay.milipay.contracts.govern;

/**
 * 定时任务执行器 SPI（P2-13）。业务模块实现并声明 jobCode，治理域负责执行记录与重跑纪律。
 * 执行器必须幂等；未知/异常返回 success=false，不吞错。
 */
public interface JobExecutor {

    String jobCode();

    Result execute(Integer shardNo);

    record Result(boolean success, int total, int fail, String message) {
    }
}
