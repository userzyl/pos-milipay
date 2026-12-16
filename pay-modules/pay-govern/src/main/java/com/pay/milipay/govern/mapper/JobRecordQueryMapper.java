package com.pay.milipay.govern.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 任务执行日志检索（§15.6.1 JOB / §15.4.3）。
 *
 * <p>平台级任务 tenant_id 为空；资金类任务另写一条 op_log（FUND_OP），
 * 本查询只负责调度执行记录，不替代操作日志。</p>
 */
@Mapper
public interface JobRecordQueryMapper {

    long searchCount(@Param("tenantId") String tenantId,
                     @Param("keyword") String keyword,
                     @Param("jobCode") String jobCode,
                     @Param("status") String status,
                     @Param("triggerType") String triggerType,
                     @Param("from") LocalDateTime from,
                     @Param("to") LocalDateTime to);

    List<Map<String, Object>> search(@Param("tenantId") String tenantId,
                                     @Param("keyword") String keyword,
                                     @Param("jobCode") String jobCode,
                                     @Param("status") String status,
                                     @Param("triggerType") String triggerType,
                                     @Param("from") LocalDateTime from,
                                     @Param("to") LocalDateTime to,
                                     @Param("offset") int offset,
                                     @Param("limit") int limit);

    Map<String, Object> findById(@Param("id") Long id, @Param("tenantId") String tenantId);

    List<Map<String, Object>> byTraceId(@Param("traceId") String traceId,
                                        @Param("tenantId") String tenantId);
}
