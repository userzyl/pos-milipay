package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.repository.EntryRepository;
import com.pay.milipay.settle.repository.model.EntryPO;
import com.pay.milipay.settle.mapper.EntryMapper;
import com.pay.milipay.settle.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class EntryRepositoryImpl extends AbstractRepository<EntryPO, EntryMapper> implements EntryRepository {

    public EntryRepositoryImpl(EntryMapper mapper) {
        super(mapper);
    }
}
