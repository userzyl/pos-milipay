package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.mapper.SourceReadinessMapper;
import com.pay.milipay.channel.repository.ChannelRepository;
import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.SourceParamRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.channel.repository.Update;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.service.impl.ChannelAdminServiceImpl;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.reverse.ReverseQueryApi;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * S01：号源上线四要素（§4.4 重排口径）与停用前闸门（§4.5 已摘路由 + 在途清零）、
 * 写路径乐观锁的正反用例。
 */
class ChannelAdminStatusGateTest {

    private SourceRepository sourceMapper;
    private SourceSceneRepository sceneMapper;
    private SourceParamRepository paramMapper;
    private SourceReadinessMapper readinessMapper;
    private TradeQueryApi tradeQueryApi;
    private ReverseQueryApi reverseQueryApi;
    private ChannelAdminService service;

    @BeforeEach
    void setUp() {
        ChannelRepository channelMapper = mock(ChannelRepository.class);
        sourceMapper = mock(SourceRepository.class);
        sceneMapper = mock(SourceSceneRepository.class);
        paramMapper = mock(SourceParamRepository.class);
        readinessMapper = mock(SourceReadinessMapper.class);
        tradeQueryApi = mock(TradeQueryApi.class);
        reverseQueryApi = mock(ReverseQueryApi.class);
        service = new ChannelAdminServiceImpl(channelMapper, sourceMapper, sceneMapper,
                paramMapper, readinessMapper, mock(SourceReadinessService.class));
        ReflectionTestUtils.setField(service, "tradeQueryApi", tradeQueryApi);
        ReflectionTestUtils.setField(service, "reverseQueryApi", reverseQueryApi);
    }

    private SourcePO source(String status) {
        SourcePO po = new SourcePO();
        po.id = 1L;
        po.version = 3;
        po.sourceNo = "SRC1";
        po.ownerTenantId = "SP1";
        po.channelCode = "WXPAY";
        po.sourceName = "号源";
        po.status = status;
        po.remainQuota = 1000L;
        po.healthScore = 99;
        return po;
    }

    /** 四要素全齐的默认打桩。 */
    private void fourElementsReady() {
        when(readinessMapper.countActiveCredential("SRC1")).thenReturn(1);
        when(sceneMapper.selectCount(any())).thenReturn(2L);
        when(paramMapper.selectCount(any())).thenReturn(1L);
        when(readinessMapper.countEffectiveCost("WXPAY", "SRC1")).thenReturn(1);
        when(readinessMapper.countSupportedCapability("WXPAY")).thenReturn(1);
        when(sourceMapper.update(any(), any())).thenReturn(1);
    }

    // ---- §4.4 四要素重排口径 ----

    @Test
    void effective_requires_active_credential() {
        when(readinessMapper.countActiveCredential("SRC1")).thenReturn(0);
        when(sourceMapper.selectOne(any())).thenReturn(source("NOT_EFFECTIVE"));

        assertThatThrownBy(() -> service.changeStatus("SRC1", "EFFECTIVE"))
                .isInstanceOfSatisfying(BizException.class, e ->
                        assertThat(e.errorCode().code()).isEqualTo("10100001"))
                .hasMessageContaining("配置不完整");
    }

    /** 要素②场景回执：opened=1 但无回执的场景行不计入（口径由 Query 谓词体现）。 */
    @Test
    void effective_requires_scene_with_receipt() {
        when(readinessMapper.countActiveCredential("SRC1")).thenReturn(1);
        when(sceneMapper.selectCount(any())).thenReturn(0L);
        when(sourceMapper.selectOne(any())).thenReturn(source("NOT_EFFECTIVE"));

        assertThatThrownBy(() -> service.changeStatus("SRC1", "EFFECTIVE"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("配置不完整");

        // 断言场景谓词带 receipt 条件：opened=1 且 receipt 非空
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(sceneMapper).selectCount(captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).contains("opened");
        assertThat(sql).contains("receipt_no");
    }

    @Test
    void effective_requires_exactly_one_effective_cost_version() {
        when(readinessMapper.countActiveCredential("SRC1")).thenReturn(1);
        when(sceneMapper.selectCount(any())).thenReturn(1L);
        when(paramMapper.selectCount(any())).thenReturn(1L);
        when(readinessMapper.countEffectiveCost("WXPAY", "SRC1")).thenReturn(2);
        when(sourceMapper.selectOne(any())).thenReturn(source("NOT_EFFECTIVE"));

        assertThatThrownBy(() -> service.changeStatus("SRC1", "EFFECTIVE"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("配置不完整");
    }

    @Test
    void effective_passes_when_four_elements_complete() {
        fourElementsReady();
        when(sourceMapper.selectOne(any())).thenReturn(source("NOT_EFFECTIVE"));

        var view = service.changeStatus("SRC1", "EFFECTIVE");

        assertThat(view.status()).isEqualTo("EFFECTIVE");
        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(sourceMapper).update(any(), update.capture());
        assertThat(update.getValue().toWrapper().getSqlSet()).contains("version");
        assertThat(update.getValue().toWrapper().getSqlSegment()).contains("owner_tenant_id");
    }

    @Test
    void effective_requires_access_params() {
        fourElementsReady();
        when(paramMapper.selectCount(any())).thenReturn(0L);
        when(sourceMapper.selectOne(any())).thenReturn(source("NOT_EFFECTIVE"));

        assertThatThrownBy(() -> service.changeStatus("SRC1", "EFFECTIVE"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("配置不完整");
    }

    // ---- §4.5 停用闸门 ----

    @Test
    void suspend_blocked_while_route_weight_version_active() {
        when(sourceMapper.selectOne(any())).thenReturn(source("EFFECTIVE"));
        when(readinessMapper.countActiveWeightVersion("SRC1")).thenReturn(1);

        assertThatThrownBy(() -> service.changeStatus("SRC1", "SUSPENDED"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("摘除");
        verifyNoInteractions(tradeQueryApi, reverseQueryApi);
    }

    @Test
    void suspend_blocked_while_in_flight_payments_exist() {
        when(sourceMapper.selectOne(any())).thenReturn(source("EFFECTIVE"));
        when(readinessMapper.countActiveWeightVersion("SRC1")).thenReturn(0);
        when(tradeQueryApi.countInFlightBySource("SP1", "SRC1")).thenReturn(2L);

        assertThatThrownBy(() -> service.changeStatus("SRC1", "SUSPENDED"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("在途");
        verifyNoInteractions(reverseQueryApi);
    }

    @Test
    void suspend_blocked_while_unfinished_refunds_exist() {
        when(sourceMapper.selectOne(any())).thenReturn(source("EFFECTIVE"));
        when(readinessMapper.countActiveWeightVersion("SRC1")).thenReturn(0);
        when(tradeQueryApi.countInFlightBySource("SP1", "SRC1")).thenReturn(0L);
        when(reverseQueryApi.countUnfinishedRefundsBySource("SP1", "SRC1")).thenReturn(1L);

        assertThatThrownBy(() -> service.changeStatus("SRC1", "SUSPENDED"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("退款");
    }

    /** fail-closed：查询服务未装配时拒绝停用，不放行带在途风险的下线。 */
    @Test
    void suspend_fail_closed_when_query_services_missing() {
        when(sourceMapper.selectOne(any())).thenReturn(source("EFFECTIVE"));
        when(readinessMapper.countActiveWeightVersion("SRC1")).thenReturn(0);
        ReflectionTestUtils.setField(service, "tradeQueryApi", null);

        assertThatThrownBy(() -> service.changeStatus("SRC1", "SUSPENDED"))
                .isInstanceOfSatisfying(BizException.class, e ->
                        assertThat(e.errorCode().code()).isEqualTo("80500001"))
                .hasMessageContaining("fail-closed");

        ReflectionTestUtils.setField(service, "tradeQueryApi", tradeQueryApi);
        ReflectionTestUtils.setField(service, "reverseQueryApi", null);
        assertThatThrownBy(() -> service.changeStatus("SRC1", "SUSPENDED"))
                .isInstanceOfSatisfying(BizException.class, e ->
                        assertThat(e.errorCode().code()).isEqualTo("80500001"));
    }

    @Test
    void suspend_passes_when_route_removed_and_in_flight_cleared() {
        when(sourceMapper.selectOne(any())).thenReturn(source("EFFECTIVE"));
        when(readinessMapper.countActiveWeightVersion("SRC1")).thenReturn(0);
        when(tradeQueryApi.countInFlightBySource("SP1", "SRC1")).thenReturn(0L);
        when(reverseQueryApi.countUnfinishedRefundsBySource("SP1", "SRC1")).thenReturn(0L);
        when(sourceMapper.update(any(), any())).thenReturn(1);

        var view = service.changeStatus("SRC1", "SUSPENDED");

        assertThat(view.status()).isEqualTo("SUSPENDED");
        verify(tradeQueryApi).countInFlightBySource("SP1", "SRC1");
        verify(reverseQueryApi).countUnfinishedRefundsBySource("SP1", "SRC1");
        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(sourceMapper).update(any(), update.capture());
        // 乐观锁：version 条件 + version 自增
        assertThat(update.getValue().toWrapper().getSqlSegment()).contains("version");
        assertThat(update.getValue().toWrapper().getSqlSet()).contains("version");
    }

    /** WARNING→EFFECTIVE 恢复路径不受停用闸门限制（只走四要素）。 */
    @Test
    void recovery_to_effective_bypasses_deactivation_gate() {
        fourElementsReady();
        when(sourceMapper.selectOne(any())).thenReturn(source("WARNING"));

        var view = service.changeStatus("SRC1", "EFFECTIVE");

        assertThat(view.status()).isEqualTo("EFFECTIVE");
        verifyNoInteractions(reverseQueryApi);
        verify(tradeQueryApi, never()).countInFlightBySource(any(), any());
    }

    /** 乐观锁冲突：update 影响行数为 0 时拒绝，不让并发修改静默覆盖。 */
    @Test
    void status_change_rejected_on_version_conflict() {
        when(sourceMapper.selectOne(any())).thenReturn(source("EFFECTIVE"));
        when(readinessMapper.countActiveWeightVersion("SRC1")).thenReturn(0);
        when(tradeQueryApi.countInFlightBySource(any(), any())).thenReturn(0L);
        when(reverseQueryApi.countUnfinishedRefundsBySource(any(), any())).thenReturn(0L);
        when(sourceMapper.update(any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.changeStatus("SRC1", "SUSPENDED"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("并发");
    }
}
