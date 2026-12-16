package com.pay.milipay.govern.controller.dto;

/** 任务执行请求。M07：资金类任务人工触发必须带已批准的 confirmation_id。 */
public record ExecuteRequest(String jobCode, Integer shardNo, Long confirmationId) {

    public ExecuteRequest(String jobCode, Integer shardNo) {
        this(jobCode, shardNo, null);
    }
}
