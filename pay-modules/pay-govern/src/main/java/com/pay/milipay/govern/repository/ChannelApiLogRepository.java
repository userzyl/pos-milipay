package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.BaseRepository;
import com.pay.milipay.govern.repository.model.ChannelApiLogPO;
import java.time.LocalDateTime;
import java.util.List;

/** channel_api_log 仓储（V103 / S09；§15.6 日志中心 CHANNEL_API 类检索）。 */
public interface ChannelApiLogRepository extends BaseRepository<ChannelApiLogPO> {

    List<ChannelApiLogPO> search(String tenantId, String operator, String keyword, String result,
                                 LocalDateTime from, LocalDateTime to, int offset, int size);

    long searchCount(String tenantId, String operator, String keyword, String result,
                     LocalDateTime from, LocalDateTime to);

    /** 带接口族/IP/商户的扩展检索：apiFamily=QUERY/CHANNEL/CALLBACK，null 表示不限。 */
    List<ChannelApiLogPO> searchScoped(String tenantId, String keyword, String result,
                                       String apiFamily, String clientIp, String mchNo,
                                       String spNo, LocalDateTime from, LocalDateTime to,
                                       int offset, int size);

    long searchScopedCount(String tenantId, String keyword, String result, String apiFamily,
                           String clientIp, String mchNo, String spNo,
                           LocalDateTime from, LocalDateTime to);

    /** 详情：平台审计 tenantId 为空；租户管理员必须带租户谓词。 */
    ChannelApiLogPO findScoped(Long id, String tenantId);

    /** traceId 聚合（可带租户收窄）。 */
    List<ChannelApiLogPO> byTraceId(String traceId, String tenantId);
}
