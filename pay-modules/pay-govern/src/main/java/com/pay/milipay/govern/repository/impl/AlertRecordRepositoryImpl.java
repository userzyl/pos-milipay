package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.AlertRecordRepository;
import com.pay.milipay.govern.repository.model.AlertRecordPO;
import com.pay.milipay.govern.mapper.AlertRecordMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class AlertRecordRepositoryImpl extends AbstractRepository<AlertRecordPO, AlertRecordMapper> implements AlertRecordRepository {

    public AlertRecordRepositoryImpl(AlertRecordMapper mapper) {
        super(mapper);
    }
}
