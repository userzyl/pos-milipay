package com.pay.milipay.govern.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** §15.6 接口调用日志（平台库 api_log，分区表）。 */
@Mapper
public interface ApiLogQueryMapper {

    long searchCount(@Param("tenantId") String tenantId, @Param("keyword") String keyword,
                     @Param("result") String result, @Param("from") LocalDateTime from,
                     @Param("to") LocalDateTime to);

    List<Map<String, Object>> search(@Param("tenantId") String tenantId,
                                     @Param("keyword") String keyword,
                                     @Param("result") String result,
                                     @Param("from") LocalDateTime from,
                                     @Param("to") LocalDateTime to,
                                     @Param("offset") int offset, @Param("limit") int limit);

    Map<String, Object> findById(@Param("id") Long id);

    /** 详情带租户谓词（平台审计 tenantId 为空）。 */
    Map<String, Object> findByIdScoped(@Param("id") Long id, @Param("tenantId") String tenantId);
}
