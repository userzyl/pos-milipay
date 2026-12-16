package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.ExportTaskRepository;
import com.pay.milipay.govern.repository.model.ExportTaskPO;
import com.pay.milipay.govern.mapper.ExportTaskMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ExportTaskRepositoryImpl extends AbstractRepository<ExportTaskPO, ExportTaskMapper> implements ExportTaskRepository {

    public ExportTaskRepositoryImpl(ExportTaskMapper mapper) {
        super(mapper);
    }
}
