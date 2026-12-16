package com.pay.milipay.govern.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** §15.6 路由决策日志（平台库 route_decision_log）。 */
@Mapper
public interface RouteDecisionLogQueryMapper {

    long searchCount(@Param("tenantId") String tenantId, @Param("keyword") String keyword,
                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    List<Map<String, Object>> search(@Param("tenantId") String tenantId,
                                     @Param("keyword") String keyword,
                                     @Param("from") LocalDateTime from,
                                     @Param("to") LocalDateTime to,
                                     @Param("offset") int offset, @Param("limit") int limit);

    Map<String, Object> findById(@Param("id") Long id);

    Map<String, Object> findByIdScoped(@Param("id") Long id, @Param("tenantId") String tenantId);

    /** traceId 链路聚合：路由决策节点（§15.6.3）。 */
    List<Map<String, Object>> byTraceId(@Param("traceId") String traceId,
                                        @Param("tenantId") String tenantId);
}
