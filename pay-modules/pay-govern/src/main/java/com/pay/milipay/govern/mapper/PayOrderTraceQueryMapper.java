package com.pay.milipay.govern.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 支付状态轨迹按 traceId 聚合（§15.6.3 链路视图的"落库"节点）。 */
@Mapper
public interface PayOrderTraceQueryMapper {

    List<Map<String, Object>> byTraceId(@Param("traceId") String traceId,
                                        @Param("tenantId") String tenantId);
}
