package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.mapper.TicketMessageMapper;
import com.pay.milipay.govern.repository.TicketMessageRepository;
import com.pay.milipay.govern.repository.model.TicketMessagePO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TicketMessageRepositoryImpl
        extends AbstractRepository<TicketMessagePO, TicketMessageMapper>
        implements TicketMessageRepository {

    public TicketMessageRepositoryImpl(TicketMessageMapper mapper) {
        super(mapper);
    }
}
