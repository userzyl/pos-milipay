package com.pay.milipay.reverse.repository.impl;

import com.pay.milipay.reverse.repository.RefundIdempotencyRepository;
import com.pay.milipay.reverse.repository.model.IdempotencyRecordPO;
import com.pay.milipay.reverse.mapper.RefundIdempotencyMapper;
import com.pay.milipay.reverse.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class RefundIdempotencyRepositoryImpl extends AbstractRepository<IdempotencyRecordPO, RefundIdempotencyMapper> implements RefundIdempotencyRepository {

    public RefundIdempotencyRepositoryImpl(RefundIdempotencyMapper mapper) {
        super(mapper);
    }
}
