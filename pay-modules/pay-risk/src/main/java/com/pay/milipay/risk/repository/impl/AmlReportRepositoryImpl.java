package com.pay.milipay.risk.repository.impl;

import com.pay.milipay.risk.repository.AmlReportRepository;
import com.pay.milipay.risk.repository.model.AmlReportPO;
import com.pay.milipay.risk.mapper.AmlReportMapper;
import com.pay.milipay.risk.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class AmlReportRepositoryImpl extends AbstractRepository<AmlReportPO, AmlReportMapper> implements AmlReportRepository {

    public AmlReportRepositoryImpl(AmlReportMapper mapper) {
        super(mapper);
    }
}
