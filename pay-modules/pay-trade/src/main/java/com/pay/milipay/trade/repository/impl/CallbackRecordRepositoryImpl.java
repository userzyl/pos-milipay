package com.pay.milipay.trade.repository.impl;

import com.pay.milipay.trade.repository.CallbackRecordRepository;
import com.pay.milipay.trade.repository.model.CallbackRecordPO;
import com.pay.milipay.trade.mapper.CallbackRecordMapper;
import com.pay.milipay.trade.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class CallbackRecordRepositoryImpl extends AbstractRepository<CallbackRecordPO, CallbackRecordMapper> implements CallbackRecordRepository {

    public CallbackRecordRepositoryImpl(CallbackRecordMapper mapper) {
        super(mapper);
    }
}
