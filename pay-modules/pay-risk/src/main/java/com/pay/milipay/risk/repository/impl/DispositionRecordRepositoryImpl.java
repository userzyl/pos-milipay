package com.pay.milipay.risk.repository.impl;

import com.pay.milipay.risk.repository.DispositionRecordRepository;
import com.pay.milipay.risk.repository.model.DispositionRecordPO;
import com.pay.milipay.risk.tenantmapper.DispositionRecordMapper;
import com.pay.milipay.risk.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class DispositionRecordRepositoryImpl extends AbstractRepository<DispositionRecordPO, DispositionRecordMapper> implements DispositionRecordRepository {

    public DispositionRecordRepositoryImpl(DispositionRecordMapper mapper) {
        super(mapper);
    }
}
