package com.pay.milipay.govern.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 回调记录检索（§15.6.1 CALLBACK / §9.9.5 回调记录页签）。
 *
 * <p>callback_record 属平台库；未解析出 pay_no 的行 tenant_id 为空，只有平台审计能查。
 * 验签失败、处理失败都必须可查，否则无法回答"为什么这笔没到账"。</p>
 */
@Mapper
public interface CallbackRecordQueryMapper {

    long searchCount(@Param("tenantId") String tenantId,
                     @Param("keyword") String keyword,
                     @Param("result") String result,
                     @Param("verifyResult") String verifyResult,
                     @Param("clientIp") String clientIp,
                     @Param("from") LocalDateTime from,
                     @Param("to") LocalDateTime to);

    List<Map<String, Object>> search(@Param("tenantId") String tenantId,
                                     @Param("keyword") String keyword,
                                     @Param("result") String result,
                                     @Param("verifyResult") String verifyResult,
                                     @Param("clientIp") String clientIp,
                                     @Param("from") LocalDateTime from,
                                     @Param("to") LocalDateTime to,
                                     @Param("offset") int offset,
                                     @Param("limit") int limit);

    Map<String, Object> findById(@Param("id") Long id, @Param("tenantId") String tenantId);

    List<Map<String, Object>> byTraceId(@Param("traceId") String traceId,
                                        @Param("tenantId") String tenantId);
}
