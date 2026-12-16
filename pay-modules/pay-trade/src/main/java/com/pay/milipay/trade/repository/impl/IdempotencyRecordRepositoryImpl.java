package com.pay.milipay.trade.repository.impl;

import com.pay.milipay.trade.repository.IdempotencyRecordRepository;
import com.pay.milipay.trade.repository.model.IdempotencyRecordPO;
import com.pay.milipay.trade.mapper.IdempotencyRecordMapper;
import com.pay.milipay.trade.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class IdempotencyRecordRepositoryImpl extends AbstractRepository<IdempotencyRecordPO, IdempotencyRecordMapper> implements IdempotencyRecordRepository {

    public IdempotencyRecordRepositoryImpl(IdempotencyRecordMapper mapper) {
        super(mapper);
    }

    @Override
    public int tryAdvanceAttempt(String tenantId, String mchNo, String idempotencyKey,
                                 int expectedAttemptNo) {
        return mapper.tryAdvanceAttempt(tenantId, mchNo, idempotencyKey, expectedAttemptNo);
    }
}
