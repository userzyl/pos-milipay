package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.TicketRepository;
import com.pay.milipay.govern.repository.model.TicketPO;
import com.pay.milipay.govern.mapper.TicketMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TicketRepositoryImpl extends AbstractRepository<TicketPO, TicketMapper> implements TicketRepository {

    public TicketRepositoryImpl(TicketMapper mapper) {
        super(mapper);
    }
}
