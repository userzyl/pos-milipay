package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.repository.SourceAppidRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.SourceAppidPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.service.impl.SourceTabServiceImpl;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.route.SourceAllocationQueryApi;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * S02 收口（39 号清单遗留 5）：saveAppid 接入三方一致校验
 * （应用↔号源↔分配，§4.10.4 第 1089 行）——此前 bind_status 客户端直传、
 * 号源不校验存在性，三方不一致的 AppID 可绑定。
 */
class SourceTabServiceAppidTest {

    private final SourceAppidRepository appidMapper = mock(SourceAppidRepository.class);
    private final SourceRepository sourceRepository = mock(SourceRepository.class);
    private SourceAllocationQueryApi allocationApi;
    private SourceTabService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        service = new SourceTabServiceImpl(mock(com.pay.milipay.channel.repository.SourceCapacityRepository.class),
                mock(com.pay.milipay.channel.repository.SourceSceneRepository.class),
                appidMapper, mock(com.pay.milipay.channel.repository.SourceParamRepository.class),
                mock(com.pay.milipay.channel.repository.SourceHealthRepository.class),
                mock(com.pay.milipay.channel.repository.CostVersionRepository.class),
                mock(ObjectProvider.class), null, sourceRepository);
        allocationApi = mock(SourceAllocationQueryApi.class);
        ObjectProvider<SourceAllocationQueryApi> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(allocationApi);
        ReflectionTestUtils.setField(service, "allocationQueryApiProvider", provider);
    }

    private SourceTabService.AppidCommand appid(String sourceNo, String bindStatus) {
        return new SourceTabService.AppidCommand(null, sourceNo, "SP1", "wxSpAppId",
                "wxSubAppId", bindStatus);
    }

    private SourcePO source() {
        SourcePO po = new SourcePO();
        po.sourceNo = "S1";
        po.channelCode = "WXPAY";
        po.ownerTenantId = "SP1";
        return po;
    }

    @Test
    void rejectsUnknownSourceAndInvalidBindStatus() {
        // 三方一致①②：号源必须存在；bind_status 值域限定（禁止客户端直传任意值）
        when(sourceRepository.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.saveAppid(appid("S1", "BOUND")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("号源不存在");

        when(sourceRepository.selectOne(any())).thenReturn(source());
        assertThatThrownBy(() -> service.saveAppid(appid("S1", "WHATEVER")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("BOUND / UNBOUND / FAILED");
        assertThatThrownBy(() -> service.saveAppid(
                        new SourceTabService.AppidCommand(null, " ", "SP1", "a", "b", "BOUND")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("号源与归属租户不能为空");
        verify(appidMapper, never()).insert(any());
    }

    @Test
    void boundWithoutActiveAllocationIsRejectedAsTripleInconsistent() {
        // 三方一致③：已绑定但号源在归属租户下无 ACTIVE 分配 → 拒绝
        when(sourceRepository.selectOne(any())).thenReturn(source());
        when(allocationApi.activeBySource("S1")).thenReturn(List.of(
                new SourceAllocationQueryApi.Allocation("OTHER-TENANT", "S1", "M1", "JSAPI")));

        assertThatThrownBy(() -> service.saveAppid(appid("S1", "BOUND")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("三方不一致")
                .hasMessageContaining("1089");
        verify(appidMapper, never()).insert(any());
        verify(appidMapper, never()).update(any(), any());
    }

    @Test
    void boundWithMatchingAllocationSavesAndUnboundSkipsAllocationCheck() {
        when(sourceRepository.selectOne(any())).thenReturn(source());
        when(allocationApi.activeBySource("S1")).thenReturn(List.of(
                new SourceAllocationQueryApi.Allocation("SP1", "S1", "M1", "JSAPI")));

        assertThatCode(() -> service.saveAppid(appid("S1", "BOUND")))
                .doesNotThrowAnyException();
        verify(appidMapper).insert(any(SourceAppidPO.class));

        // UNBOUND：无需分配关系校验
        assertThatCode(() -> service.saveAppid(appid("S1", "UNBOUND")))
                .doesNotThrowAnyException();
        Mockito.verify(appidMapper, Mockito.times(2)).insert(any(SourceAppidPO.class));
    }

    @Test
    void updateCannotRebindSourceAndMissingAllocationApiDegrades() {
        when(sourceRepository.selectOne(any())).thenReturn(source());
        SourceAppidPO existing = new SourceAppidPO();
        existing.id = 7L;
        existing.sourceNo = "S1";
        when(appidMapper.selectById(7L)).thenReturn(existing);

        // 更新路径改绑号源 → 拒绝（应用↔号源一致）
        assertThatThrownBy(() -> service.saveAppid(new SourceTabService.AppidCommand(7L, "S2",
                "SP1", "a", "b", "UNBOUND")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不允许直接改绑");
        verify(appidMapper, never()).update(any(), any());

        // 分配契约未装配（单测/过渡期）→ 第③步降级跳过（warn），配置仍可保存
        ReflectionTestUtils.setField(service, "allocationQueryApiProvider",
                mock(ObjectProvider.class));
        assertThatCode(() -> service.saveAppid(new SourceTabService.AppidCommand(7L, "S1",
                "SP1", "a", "b", "BOUND")))
                .doesNotThrowAnyException();
        verify(appidMapper).update(any(), any());
    }
}
