package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.repository.ChannelRepository;
import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.ChannelPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.contracts.govern.ExportDataApi;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 渠道/号源导出数据端口（B1 导出槽位，P-OP-01/12）。
 *
 * <p>字段对齐 01/08 页面主列表：渠道含通道商；号源含渠道名与剩余额度。
 * 分页下推数据库（LIMIT/OFFSET），不再全量加载后截断（B6A-P3-4）。
 * <b>成本/净利永不导出</b>（§3.12.3 L690 / P0-06）：这里刻意不读出成本表。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelExportDataApi implements ExportDataApi {

    /** §4.10.5：分配关系导出（定义在本模块，避免改 pay-contracts 的他人文件）。 */
    public static final String ALLOCATIONS = "ALLOCATIONS";
    /** §4.10.5 / §4.12.2：凭证到期清单，只导到期日与状态。 */
    public static final String CREDENTIALS_EXPIRING = "CREDENTIALS_EXPIRING";

    private static final int PAGE = 200;

    private final ChannelRepository channelRepository;
    private final SourceRepository sourceRepository;

    /** 分配/凭证到期的只读导出 SQL；未装配（单测）时两类导出降级为空。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.channel.mapper.ChannelExportMapper exportMapper;

    public ChannelExportDataApi(ChannelRepository channelRepository,
                                SourceRepository sourceRepository) {
        this.channelRepository = channelRepository;
        this.sourceRepository = sourceRepository;
    }

    @Override
    public boolean supports(String kind) {
        return CHANNELS.equals(kind) || SOURCES.equals(kind) || ALLOCATIONS.equals(kind)
                || CREDENTIALS_EXPIRING.equals(kind);
    }

    @Override
    public List<Map<String, Object>> rows(String kind, Map<String, Object> filters, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        if (ALLOCATIONS.equals(kind)) {
            return paged(limit, (pageSize, offset) -> exportMapper.selectAllocations(pageSize, offset));
        }
        if (CREDENTIALS_EXPIRING.equals(kind)) {
            return paged(limit,
                    (pageSize, offset) -> exportMapper.selectExpiringCredentials(pageSize, offset));
        }
        return CHANNELS.equals(kind) ? channelRows(limit) : sourceRows(channelCode(filters), limit);
    }

    /** 通用分页：SQL 自带 LIMIT/OFFSET，逐页取到 limit 为止。 */
    private List<Map<String, Object>> paged(int limit, PageReader reader) {
        if (exportMapper == null) {
            return List.of();
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        int offset = 0;
        while (rows.size() < limit) {
            int pageSize = Math.min(PAGE, limit - rows.size());
            List<Map<String, Object>> page = reader.read(pageSize, offset);
            if (page == null || page.isEmpty()) {
                break;
            }
            rows.addAll(page);
            offset += page.size();
            if (page.size() < pageSize) {
                break;
            }
        }
        return rows;
    }

    @FunctionalInterface
    private interface PageReader {
        List<Map<String, Object>> read(int pageSize, int offset);
    }

    private static String channelCode(Map<String, Object> filters) {
        Object value = filters == null ? null : filters.get("channel_code");
        return value == null || value.toString().isBlank() ? null : value.toString();
    }

    private List<Map<String, Object>> channelRows(int limit) {
        List<Map<String, Object>> rows = new ArrayList<>();
        int offset = 0;
        while (rows.size() < limit) {
            int pageSize = Math.min(PAGE, limit - rows.size());
            List<ChannelPO> page = channelRepository.selectList(new Query<ChannelPO>()
                    .orderByAsc("sort_no", "id")
                    .last("LIMIT " + pageSize + " OFFSET " + offset));
            if (page.isEmpty()) {
                break;
            }
            for (ChannelPO channel : page) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("channel_code", channel.channelCode);
                row.put("channel_name", channel.channelName);
                row.put("channel_type", channel.channelType);
                row.put("upstream_code", channel.upstreamCode);
                row.put("coop_level", channel.coopLevel);
                row.put("status", channel.status);
                row.put("sort_no", channel.sortNo);
                rows.add(row);
            }
            offset += page.size();
            if (page.size() < pageSize) {
                break;
            }
        }
        return rows;
    }

    private List<Map<String, Object>> sourceRows(String channelCode, int limit) {
        Map<String, String> channelNames = channelNames();
        List<Map<String, Object>> rows = new ArrayList<>();
        int offset = 0;
        while (rows.size() < limit) {
            int pageSize = Math.min(PAGE, limit - rows.size());
            Query<SourcePO> query = new Query<>();
            if (channelCode != null) {
                query.eq("channel_code", channelCode);
            }
            query.orderByAsc("id").last("LIMIT " + pageSize + " OFFSET " + offset);
            List<SourcePO> page = sourceRepository.selectList(query);
            if (page.isEmpty()) {
                break;
            }
            for (SourcePO source : page) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("source_no", source.sourceNo);
                row.put("source_name", source.sourceName);
                row.put("channel_code", source.channelCode);
                row.put("channel_name", channelNames.get(source.channelCode));
                row.put("owner_tenant_id", source.ownerTenantId);
                row.put("upstream_type", source.upstreamType);
                row.put("status", source.status);
                row.put("remain_quota", source.remainQuota);
                row.put("success_rate", source.successRate);
                row.put("unknown_cnt", source.unknownCnt);
                row.put("health_score", source.healthScore);
                rows.add(row);
            }
            offset += page.size();
            if (page.size() < pageSize) {
                break;
            }
        }
        return rows;
    }

    private Map<String, String> channelNames() {
        Map<String, String> names = new HashMap<>();
        for (ChannelPO channel : channelRepository.selectList(new Query<ChannelPO>())) {
            names.put(channel.channelCode, channel.channelName);
        }
        return names;
    }
}
