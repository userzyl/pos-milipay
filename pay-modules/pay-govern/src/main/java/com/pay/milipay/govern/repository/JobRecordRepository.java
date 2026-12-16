package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.BaseRepository;
import com.pay.milipay.govern.repository.model.JobRecordPO;
import java.time.LocalDateTime;
import java.util.List;


public interface JobRecordRepository extends BaseRepository<JobRecordPO> {

    /** S09：执行记录分页；V103 补 trigger_type 与 planned_at 时间范围筛选。 */
    List<JobRecordPO> selectPage(String jobCode, String status, String triggerType,
                                 LocalDateTime from, LocalDateTime to, int offset, int size);

    long countFiltered(String jobCode, String status, String triggerType,
                       LocalDateTime from, LocalDateTime to);
}
