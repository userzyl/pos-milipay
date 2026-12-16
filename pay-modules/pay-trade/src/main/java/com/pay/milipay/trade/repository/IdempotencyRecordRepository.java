package com.pay.milipay.trade.repository;

import com.pay.milipay.trade.repository.BaseRepository;
import com.pay.milipay.trade.repository.model.IdempotencyRecordPO;

public interface IdempotencyRecordRepository extends BaseRepository<IdempotencyRecordPO> {

    /**
     * P1-12：重付并发抢占（条件推进 attempt_no）。
     * 返回 0 表示并发竞争（已被其他请求推进），调用方必须重读最新记录并按重放/拒绝处理。
     */
    int tryAdvanceAttempt(String tenantId, String mchNo, String idempotencyKey,
                          int expectedAttemptNo);
}
