package com.pay.milipay.reverse.repository.impl;

import com.pay.milipay.reverse.repository.RefundOrderTraceRepository;
import com.pay.milipay.reverse.repository.model.RefundOrderTracePO;
import com.pay.milipay.reverse.mapper.RefundOrderTraceMapper;
import com.pay.milipay.reverse.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class RefundOrderTraceRepositoryImpl extends AbstractRepository<RefundOrderTracePO, RefundOrderTraceMapper> implements RefundOrderTraceRepository {

    public RefundOrderTraceRepositoryImpl(RefundOrderTraceMapper mapper) {
        super(mapper);
    }
}
