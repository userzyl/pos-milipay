package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.TerminalRepository;
import com.pay.milipay.merchant.repository.model.TerminalPO;
import com.pay.milipay.merchant.mapper.TerminalMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class TerminalRepositoryImpl extends AbstractRepository<TerminalPO, TerminalMapper> implements TerminalRepository {

    public TerminalRepositoryImpl(TerminalMapper mapper) {
        super(mapper);
    }
}
