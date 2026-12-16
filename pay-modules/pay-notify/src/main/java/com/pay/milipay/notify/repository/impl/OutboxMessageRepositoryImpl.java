package com.pay.milipay.notify.repository.impl;

import com.pay.milipay.notify.repository.OutboxMessageRepository;
import com.pay.milipay.notify.repository.model.OutboxMessagePO;
import com.pay.milipay.notify.mapper.OutboxMessageMapper;
import com.pay.milipay.notify.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class OutboxMessageRepositoryImpl extends AbstractRepository<OutboxMessagePO, OutboxMessageMapper> implements OutboxMessageRepository {

    public OutboxMessageRepositoryImpl(OutboxMessageMapper mapper) {
        super(mapper);
    }
}
