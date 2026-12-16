package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.repository.ChannelRepository;
import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.ChannelPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.service.impl.ChannelExportDataApi;
import com.pay.milipay.contracts.govern.ExportDataApi;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** B6A-P2-1/P3-4：渠道/号源导出字段与分页下推；成本列永不导出（§3.12.3 / P0-06）。 */
class ChannelExportDataApiTest {

    private final ChannelRepository channels = mock(ChannelRepository.class);
    private final SourceRepository sources = mock(SourceRepository.class);
    private final ChannelExportDataApi api = new ChannelExportDataApi(channels, sources);

    private ChannelPO channel(String code, String name) {
        ChannelPO po = new ChannelPO();
        po.channelCode = code;
        po.channelName = name;
        po.channelType = "WX";
        po.upstreamCode = "UP-" + code;
        po.coopLevel = "L1";
        po.status = "ONLINE";
        po.sortNo = 1;
        return po;
    }

    private SourcePO source(String no, String channelCode) {
        SourcePO po = new SourcePO();
        po.sourceNo = no;
        po.sourceName = "号源-" + no;
        po.channelCode = channelCode;
        po.ownerTenantId = "SP1";
        po.upstreamType = "DIRECT";
        po.status = "EFFECTIVE";
        po.remainQuota = 8800L;
        po.healthScore = 99;
        po.unknownCnt = 2;
        return po;
    }

    @Test
    void channelRowsCarryUpstreamWithoutCostColumns() {
        when(channels.selectList(any())).thenReturn(List.of(channel("WXPAY", "微信")));

        List<Map<String, Object>> rows = api.rows(ExportDataApi.CHANNELS, Map.of(), 10000);

        assertThat(rows).hasSize(1);
        Map<String, Object> row = rows.get(0);
        assertThat(row.keySet()).containsExactly("channel_code", "channel_name", "channel_type",
                "upstream_code", "coop_level", "status", "sort_no");
        assertThat(row.get("upstream_code")).isEqualTo("UP-WXPAY");
        assertThat(row.keySet()).doesNotContain("cost_version_no", "cost_fen");
    }

    @Test
    void channelQueryPushesLimitToDatabase() {
        when(channels.selectList(any())).thenReturn(List.of());

        api.rows(ExportDataApi.CHANNELS, Map.of(), 10000);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Query<ChannelPO>> captor = ArgumentCaptor.forClass(Query.class);
        verify(channels).selectList(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("LIMIT 200 OFFSET 0");
    }

    @Test
    void sourceRowsCarryChannelNameRemainQuotaWithoutCostColumns() {
        when(channels.selectList(any())).thenReturn(List.of(channel("WXPAY", "微信")));
        when(sources.selectList(any())).thenReturn(List.of(source("S1", "WXPAY")));

        List<Map<String, Object>> rows = api.rows(ExportDataApi.SOURCES, Map.of(), 10000);

        assertThat(rows).hasSize(1);
        Map<String, Object> row = rows.get(0);
        assertThat(row.keySet()).containsExactly("source_no", "source_name", "channel_code",
                "channel_name", "owner_tenant_id", "upstream_type", "status", "remain_quota",
                "success_rate", "unknown_cnt", "health_score");
        assertThat(row.get("channel_name")).isEqualTo("微信");
        assertThat(row.get("remain_quota")).isEqualTo(8800L);
        assertThat(row.keySet()).doesNotContain("cost_version_no", "cost_fen");
    }

    @Test
    void sourceFilterIsPassedToQuery() {
        when(channels.selectList(any())).thenReturn(List.of());
        when(sources.selectList(any())).thenReturn(List.of());

        api.rows(ExportDataApi.SOURCES, Map.of("channel_code", "ALIPAY"), 10);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Query<SourcePO>> captor = ArgumentCaptor.forClass(Query.class);
        verify(sources).selectList(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("channel_code").contains("LIMIT 10");
    }
}
