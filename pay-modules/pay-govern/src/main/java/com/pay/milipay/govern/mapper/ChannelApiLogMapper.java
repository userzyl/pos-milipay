package com.pay.milipay.govern.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.govern.repository.model.ChannelApiLogPO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 渠道交互日志检索（§15.6.2）：统一条件 + 资金类字段；SQL 全部在 mapper XML。
 *
 * <p>{@code apiFamily}：CHANNEL 全部 / QUERY 查单（QUERY、REFUND_QUERY）
 * / CALLBACK 回调（NOTIFY、NOTIFY_VERIFY）。</p>
 */
@Mapper
public interface ChannelApiLogMapper extends BaseMapper<ChannelApiLogPO> {

    List<ChannelApiLogPO> searchLogs(@Param("tenantId") String tenantId,
                                     @Param("keyword") String keyword,
                                     @Param("result") String result,
                                     @Param("apiFamily") String apiFamily,
                                     @Param("clientIp") String clientIp,
                                     @Param("mchNo") String mchNo,
                                     @Param("spNo") String spNo,
                                     @Param("from") LocalDateTime from,
                                     @Param("to") LocalDateTime to,
                                     @Param("offset") int offset,
                                     @Param("limit") int limit);

    long searchLogsCount(@Param("tenantId") String tenantId,
                         @Param("keyword") String keyword,
                         @Param("result") String result,
                         @Param("apiFamily") String apiFamily,
                         @Param("clientIp") String clientIp,
                         @Param("mchNo") String mchNo,
                         @Param("spNo") String spNo,
                         @Param("from") LocalDateTime from,
                         @Param("to") LocalDateTime to);

    ChannelApiLogPO findLog(@Param("id") Long id, @Param("tenantId") String tenantId);

    List<ChannelApiLogPO> byTraceId(@Param("traceId") String traceId,
                                    @Param("tenantId") String tenantId);
}
