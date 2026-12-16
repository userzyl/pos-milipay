package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.ChannelApiLogRepository;
import com.pay.milipay.govern.repository.model.ChannelApiLogPO;
import com.pay.milipay.govern.mapper.ChannelApiLogMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

/**
 * channel_api_log 仓储：平台库日志表，SQL 全部走 {@code mapper/govern/ChannelApiLogMapper.xml}。
 *
 * <p>tenant_id 列由 V20261213300000 补齐；平台级出站日志（无订单上下文）为空，
 * 因此平台审计与租户管理员查询口径不同：租户管理员只用带 tenant 谓词的路径。</p>
 */
@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ChannelApiLogRepositoryImpl extends AbstractRepository<ChannelApiLogPO, ChannelApiLogMapper>
        implements ChannelApiLogRepository {

    public ChannelApiLogRepositoryImpl(ChannelApiLogMapper mapper) {
        super(mapper);
    }

    @Override
    public List<ChannelApiLogPO> search(String tenantId, String operator, String keyword,
                                        String result, LocalDateTime from, LocalDateTime to,
                                        int offset, int size) {
        return mapper.searchLogs(tenantId, keyword, result, null, null, null, null, from, to,
                offset, size);
    }

    @Override
    public long searchCount(String tenantId, String operator, String keyword, String result,
                            LocalDateTime from, LocalDateTime to) {
        return mapper.searchLogsCount(tenantId, keyword, result, null, null, null, null,
                from, to);
    }

    @Override
    public List<ChannelApiLogPO> searchScoped(String tenantId, String keyword, String result,
                                              String apiFamily, String clientIp, String mchNo,
                                              String spNo, LocalDateTime from, LocalDateTime to,
                                              int offset, int size) {
        return mapper.searchLogs(tenantId, keyword, result, apiFamily, clientIp, mchNo, spNo,
                from, to, offset, size);
    }

    @Override
    public long searchScopedCount(String tenantId, String keyword, String result,
                                  String apiFamily, String clientIp, String mchNo, String spNo,
                                  LocalDateTime from, LocalDateTime to) {
        return mapper.searchLogsCount(tenantId, keyword, result, apiFamily, clientIp, mchNo,
                spNo, from, to);
    }

    @Override
    public ChannelApiLogPO findScoped(Long id, String tenantId) {
        return mapper.findLog(id, tenantId);
    }

    @Override
    public List<ChannelApiLogPO> byTraceId(String traceId, String tenantId) {
        return mapper.byTraceId(traceId, tenantId);
    }
}
