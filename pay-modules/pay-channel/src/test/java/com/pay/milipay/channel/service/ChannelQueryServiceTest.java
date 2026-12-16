package com.pay.milipay.channel.service;

import com.pay.milipay.channel.*;
import com.pay.milipay.channel.service.*;
import com.pay.milipay.channel.repository.*;
import com.pay.milipay.channel.repository.model.*;

import com.pay.milipay.channel.service.impl.ChannelQueryServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.model.CostVersionPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.repository.ChannelCapabilityRepository;
import com.pay.milipay.channel.repository.ChannelRepository;
import com.pay.milipay.channel.repository.CostVersionRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.channel.service.ChannelQueryService;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.context.TenantPrincipal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** P2-5 / ADR-0005：号源级成本优先，缺失时回退渠道级（source_no=NULL）。 */
class ChannelQueryServiceTest {

    private final ChannelRepository channelMapper = mock(ChannelRepository.class);
    private final SourceRepository sourceMapper = mock(SourceRepository.class);
    private final SourceSceneRepository sceneMapper = mock(SourceSceneRepository.class);
    private final ChannelCapabilityRepository capabilityMapper = mock(ChannelCapabilityRepository.class);
    private final CostVersionRepository costVersionMapper = mock(CostVersionRepository.class);
    private final ChannelMaintainWindowRepository maintainWindowMapper =
            mock(ChannelMaintainWindowRepository.class);

    private ChannelQueryService service() {
        com.pay.milipay.channel.service.impl.CapacityReservationApiImpl capacityApi =
                mock(com.pay.milipay.channel.service.impl.CapacityReservationApiImpl.class);
        when(capacityApi.dailyLimit(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Long.MAX_VALUE);
        return new ChannelQueryServiceImpl(channelMapper, sourceMapper, sceneMapper,
                capabilityMapper, costVersionMapper, maintainWindowMapper,
                capacityApi, mock(CapacityReservationService.class), new ObjectMapper());
    }

    private CostVersionPO version(String sourceNo) {
        CostVersionPO po = new CostVersionPO();
        po.channelCode = "WXPAY";
        po.sourceNo = sourceNo;
        po.versionNo = sourceNo == null ? "CV-CHANNEL" : "CV-SOURCE";
        po.ownerTenantId = "SP1";
        po.effectiveFrom = LocalDateTime.now().minusDays(1);
        po.status = "EFFECTIVE";
        return po;
    }

    @Test
    void source_level_cost_takes_priority() {
        when(costVersionMapper.selectList(any())).thenReturn(List.of(version("S1")));

        Optional<com.pay.milipay.contracts.channel.ChannelQueryApi.CostSnapshot> cost =
                service().currentCost("WXPAY", "S1");

        assertThat(cost).isPresent();
        assertThat(cost.get().versionNo()).isEqualTo("CV-SOURCE");
    }

    @Test
    void missing_source_level_falls_back_to_channel_level() {
        when(costVersionMapper.selectList(any())).thenReturn(List.of(), List.of(version(null)));

        Optional<com.pay.milipay.contracts.channel.ChannelQueryApi.CostSnapshot> cost =
                service().currentCost("WXPAY", "S1");

        assertThat(cost).isPresent();
        assertThat(cost.get().versionNo()).isEqualTo("CV-CHANNEL");
        assertThat(cost.get().sourceNo()).isNull();
    }

    @Test
    void duplicate_effective_cost_versions_fail_closed() {
        when(costVersionMapper.selectList(any())).thenReturn(
                List.of(version("S1"), version("S1")));

        assertThat(service().currentCost("WXPAY", "S1")).isEmpty();
    }

    @Test
    void lowestCostBpPicksMinAcrossOwnedSources() {
        SourcePO s1 = source("S1");
        SourcePO s2 = source("S2");
        when(sourceMapper.selectList(any())).thenReturn(List.of(s1, s2));
        when(costVersionMapper.selectList(any())).thenReturn(
                List.of(costVersion("S1", "{\"cost_bp\":15}")),
                List.of(costVersion("S2", "{\"cost_bp\":12}")));

        assertThat(service().lowestCostBp("SP1")).hasValue(12);
        assertThat(service().lowestCostBp(" ")).isEmpty();
    }

    private static SourcePO source(String sourceNo) {
        SourcePO po = new SourcePO();
        po.sourceNo = sourceNo;
        po.channelCode = "WXPAY";
        po.ownerTenantId = "SP1";
        po.status = "EFFECTIVE";
        return po;
    }

    private static CostVersionPO costVersion(String sourceNo, String itemsJson) {
        CostVersionPO po = new CostVersionPO();
        po.channelCode = "WXPAY";
        po.sourceNo = sourceNo;
        po.versionNo = "CV-" + sourceNo;
        po.ownerTenantId = "SP1";
        po.effectiveFrom = LocalDateTime.now().minusDays(1);
        po.status = "EFFECTIVE";
        po.itemsJson = itemsJson;
        return po;
    }

    @Test
    void owner_tenant_lookup_delegates_and_restores_caller_context() {
        when(sourceMapper.selectOwnerBySourceNo("S1")).thenReturn("SP1");
        TenantPrincipal caller = new TenantPrincipal("M1", "SP1", DataScope.MERCHANT, "MCH", "u1");
        TenantContext.set(caller);
        try {
            assertThat(service().ownerTenantOf("S1")).contains("SP1");
            // 临时平台主体只用于这一条只读查询，查完必须恢复调用方上下文。
            assertThat(TenantContext.current()).isSameAs(caller);
            assertThat(service().ownerTenantOf("  ")).isEmpty();
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void available_sources_filter_owner_tenant_and_reject_blank_tenant() {
        SourcePO source = new SourcePO();
        source.sourceNo = "S1";
        source.channelCode = "WXPAY";
        source.ownerTenantId = "SP1";
        source.status = "EFFECTIVE";
        source.remainQuota = 100L;
        source.healthScore = 90;
        when(sourceMapper.selectList(any())).thenReturn(List.of(source));
        ChannelPO online = new ChannelPO();
        online.channelCode = "WXPAY";
        online.status = "ONLINE";
        when(channelMapper.selectOne(any())).thenReturn(online);
        when(sceneMapper.selectList(any())).thenReturn(List.of());
        when(capabilityMapper.selectList(any())).thenReturn(List.of());
        when(costVersionMapper.selectList(any())).thenReturn(List.of(version("S1")));

        var list = service().availableSources("SP1", "WXPAY", null);

        assertThat(list).hasSize(1);
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(sourceMapper).selectList(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("owner_tenant_id");
        assertThat(captor.getValue().toWrapper().getParamNameValuePairs().values()).contains("SP1");

        assertThatThrownBy(() -> service().availableSources(" ", "WXPAY", "S1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
    }

    @Test
    void active_maintenance_window_removes_channel_from_candidates() {
        SourcePO source = new SourcePO();
        source.sourceNo = "S1";
        source.channelCode = "WXPAY";
        source.ownerTenantId = "SP1";
        source.status = "EFFECTIVE";
        source.remainQuota = 100L;
        source.healthScore = 90;
        when(sourceMapper.selectList(any())).thenReturn(List.of(source));
        ChannelPO online = new ChannelPO();
        online.channelCode = "WXPAY";
        online.status = "ONLINE";
        when(channelMapper.selectOne(any())).thenReturn(online);
        when(maintainWindowMapper.selectCount(any())).thenReturn(1L);

        assertThat(service().availableSources("SP1", "WXPAY", null)).isEmpty();
    }
}
