package com.pay.milipay.route.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.config.PlatformConfigApi;
import com.pay.milipay.contracts.govern.JobExecutor.Result;
import com.pay.milipay.route.mapper.RouteFailureStatMapper;
import com.pay.milipay.route.repository.DegradeSwitchRepository;
import com.pay.milipay.route.repository.model.DegradeSwitchPO;
import com.pay.milipay.route.repository.model.RouteSourceActivityPO;
import com.pay.milipay.route.service.RouteAdminService.DegradeCommand;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * S02（自动降级 T-39）：失败率超阈值写 degrade_switch（SOURCE/CHANNEL，SYSTEM）；
 * 未超阈值/样本不足/已有未恢复开关/配置契约未装配时不写。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RouteAutoDegradeJobExecutorTest {

    @Mock private RouteFailureStatMapper statMapper;
    @Mock private DegradeSwitchRepository degradeMapper;
    @Mock private RouteAdminService adminService;
    @Mock private org.springframework.beans.factory.ObjectProvider<PlatformConfigApi> configProvider;

    private RouteAutoDegradeJobExecutor executor;

    @BeforeEach
    void setUp() {
        executor = new RouteAutoDegradeJobExecutor(statMapper, degradeMapper, adminService,
                configProvider);
    }

    private PlatformConfigApi defaultConfig() {
        PlatformConfigApi api = mock(PlatformConfigApi.class);
        when(api.valueAsLong(anyString(), any())).thenReturn(OptionalLong.empty());
        when(configProvider.getIfAvailable()).thenReturn(api);
        return api;
    }

    private void stubActive(String sourceId, String channelCode) {
        RouteSourceActivityPO po = new RouteSourceActivityPO();
        po.sourceId = sourceId;
        po.channelCode = channelCode;
        when(statMapper.selectActiveSources(any())).thenReturn(List.of(po));
    }

    /** 造 20 笔样本：failedCount 笔 FAILED，其余 SUCCESS。 */
    private List<String> statuses(int failedCount) {
        List<String> list = new ArrayList<>();
        for (int i = 0; i < failedCount; i++) {
            list.add("FAILED");
        }
        while (list.size() < 20) {
            list.add("SUCCESS");
        }
        return list;
    }

    @Test
    void triggersDegradeWhenSourceFailureRateExceedsThreshold() {
        defaultConfig();
        stubActive("S1", "WXPAY");
        // 7/20 = 35% ≥ 30% → 号源级触发；渠道级全成功不触发
        when(statMapper.selectLastStatusesBySource(anyString(), any(), anyInt()))
                .thenReturn(statuses(7));
        when(statMapper.selectLastStatusesByChannel(anyString(), any(), anyInt()))
                .thenReturn(statuses(0));
        when(degradeMapper.selectList(any())).thenReturn(List.of());

        Result result = executor.execute(null);

        assertThat(result.success()).isTrue();
        assertThat(result.message()).contains("degraded=1");
        ArgumentCaptor<DegradeCommand> captor = ArgumentCaptor.forClass(DegradeCommand.class);
        verify(adminService).triggerDegrade(captor.capture());
        DegradeCommand command = captor.getValue();
        assertThat(command.scopeType()).isEqualTo("SOURCE");
        assertThat(command.scopeValue()).isEqualTo("S1");
        assertThat(command.triggeredBy()).isEqualTo("SYSTEM");
        assertThat(command.reason()).contains("失败率 35.0%").contains("自动降级");
    }

    @Test
    void doesNotTriggerBelowThreshold() {
        defaultConfig();
        stubActive("S1", "WXPAY");
        // 5/20 = 25% < 30%
        when(statMapper.selectLastStatusesBySource(anyString(), any(), anyInt()))
                .thenReturn(statuses(5));
        when(statMapper.selectLastStatusesByChannel(anyString(), any(), anyInt()))
                .thenReturn(statuses(0));

        Result result = executor.execute(null);

        assertThat(result.message()).contains("degraded=0");
        verify(adminService, never()).triggerDegrade(any(DegradeCommand.class));
    }

    @Test
    void doesNotTriggerWhenSampleTooSmall() {
        defaultConfig();
        stubActive("S1", "WXPAY");
        // 样本 3 笔 < 窗口一半(10)，即使全失败也不动作（防低流量误降级）
        when(statMapper.selectLastStatusesBySource(anyString(), any(), anyInt()))
                .thenReturn(List.of("FAILED", "FAILED", "FAILED"));
        when(statMapper.selectLastStatusesByChannel(anyString(), any(), anyInt()))
                .thenReturn(List.of());

        Result result = executor.execute(null);

        assertThat(result.message()).contains("degraded=0");
        verify(adminService, never()).triggerDegrade(any(DegradeCommand.class));
    }

    @Test
    void skipsWhenActiveSwitchAlreadyExists() {
        defaultConfig();
        stubActive("S1", "WXPAY");
        when(statMapper.selectLastStatusesBySource(anyString(), any(), anyInt()))
                .thenReturn(statuses(20));
        when(statMapper.selectLastStatusesByChannel(anyString(), any(), anyInt()))
                .thenReturn(statuses(20));
        DegradeSwitchPO active = new DegradeSwitchPO();
        active.scopeType = "SOURCE";
        active.scopeValue = "S1";
        when(degradeMapper.selectList(any())).thenReturn(List.of(active));

        Result result = executor.execute(null);

        assertThat(result.message()).contains("degraded=0");
        verify(adminService, never()).triggerDegrade(any(DegradeCommand.class));
    }

    @Test
    void skipsWholeRunWhenConfigApiNotAssembled() {
        when(configProvider.getIfAvailable()).thenReturn(null);

        Result result = executor.execute(null);

        assertThat(result.message()).contains("skipped");
        verify(adminService, never()).triggerDegrade(any(DegradeCommand.class));
        verify(statMapper, never()).selectActiveSources(any());
    }

    @Test
    void triggersChannelLevelDegradeWhenWholeChannelDegrades() {
        defaultConfig();
        stubActive("S1", "WXPAY");
        // 号源级 25% 未达标；渠道级 40% ≥ 30% → 渠道级触发
        when(statMapper.selectLastStatusesBySource(anyString(), any(), anyInt()))
                .thenReturn(statuses(5));
        when(statMapper.selectLastStatusesByChannel(anyString(), any(), anyInt()))
                .thenReturn(statuses(8));
        when(degradeMapper.selectList(any())).thenReturn(List.of());

        Result result = executor.execute(null);

        assertThat(result.message()).contains("degraded=1");
        ArgumentCaptor<DegradeCommand> captor = ArgumentCaptor.forClass(DegradeCommand.class);
        verify(adminService).triggerDegrade(captor.capture());
        assertThat(captor.getValue().scopeType()).isEqualTo("CHANNEL");
        assertThat(captor.getValue().scopeValue()).isEqualTo("WXPAY");
    }
}
