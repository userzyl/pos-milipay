package com.pay.milipay.govern.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.govern.repository.model.JobRecordPO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** JobRecord Mapper；复杂查询写在 XML。 */
@Mapper
public interface JobRecordMapper extends BaseMapper<JobRecordPO> {

    /** S09：执行记录分页（jobCode/status/triggerType/时间范围可空）。 */
    List<JobRecordPO> selectPage(@Param("jobCode") String jobCode,
                                 @Param("status") String status,
                                 @Param("triggerType") String triggerType,
                                 @Param("from") LocalDateTime from,
                                 @Param("to") LocalDateTime to,
                                 @Param("offset") int offset,
                                 @Param("size") int size);

    long countFiltered(@Param("jobCode") String jobCode,
                       @Param("status") String status,
                       @Param("triggerType") String triggerType,
                       @Param("from") LocalDateTime from,
                       @Param("to") LocalDateTime to);
}
