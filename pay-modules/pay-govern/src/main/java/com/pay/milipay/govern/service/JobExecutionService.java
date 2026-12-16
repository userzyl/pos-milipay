package com.pay.milipay.govern.service;

import com.pay.milipay.govern.repository.model.JobRecordPO;

public interface JobExecutionService {

    /** 调度/内部触发：不要求双人确认（信任通道由调度器控制）。 */
    public JobRecordPO execute(String jobCode, String operator, Integer shardNo);

    /**
     * 人工触发（M07）：资金类任务必须带已批准的确认单。
     */
    JobRecordPO execute(String jobCode, String operator, Integer shardNo, Long confirmationId);
}
