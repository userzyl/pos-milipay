package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.JobRecordRepository;
import com.pay.milipay.govern.repository.model.JobRecordPO;
import com.pay.milipay.govern.mapper.JobRecordMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobRecordRepositoryImpl extends AbstractRepository<JobRecordPO, JobRecordMapper> implements JobRecordRepository {

    private final JobRecordMapper mapper;

    public JobRecordRepositoryImpl(JobRecordMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public List<JobRecordPO> selectPage(String jobCode, String status, String triggerType,
                                        LocalDateTime from, LocalDateTime to,
                                        int offset, int size) {
        return mapper.selectPage(jobCode, status, triggerType, from, to, offset, size);
    }

    @Override
    public long countFiltered(String jobCode, String status, String triggerType,
                              LocalDateTime from, LocalDateTime to) {
        return mapper.countFiltered(jobCode, status, triggerType, from, to);
    }
}
