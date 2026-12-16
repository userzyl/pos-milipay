package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.mapper.SourceReadinessMapper;
import com.pay.milipay.channel.repository.ChannelRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.channel.repository.model.ChannelPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.repository.model.SourceScenePO;
import com.pay.milipay.channel.service.impl.ChannelAdminServiceImpl;
import com.pay.milipay.common.error.BizException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** M-04/S01：渠道/号源创建接口的最小校验与落库语义。 */
class ChannelAdminCreateTest {

    private final ChannelRepository channelMapper = mock(ChannelRepository.class);
    private final SourceRepository sourceMapper = mock(SourceRepository.class);
    private final SourceSceneRepository sceneMapper = mock(SourceSceneRepository.class);
    private final SourceReadinessMapper readinessMapper = mock(SourceReadinessMapper.class);
    private final SourceReadinessService readinessService = mock(SourceReadinessService.class);
    private final ChannelAdminService service = new ChannelAdminServiceImpl(channelMapper,
            sourceMapper, sceneMapper, mock(com.pay.milipay.channel.repository.SourceParamRepository.class),
            readinessMapper, readinessService);

    @Test
    void create_channel_defaults_to_offline_and_uppercases_code() {
        ChannelAdminService.ChannelView view = service.createChannel(
                new ChannelAdminService.CreateChannelCommand("wxpay2", "微信二", "WX", "l0", 3, "x"));

        assertThat(view.channelCode()).isEqualTo("WXPAY2");
        assertThat(view.status()).isEqualTo("OFFLINE");
        ArgumentCaptor<ChannelPO> captor = ArgumentCaptor.forClass(ChannelPO.class);
        verify(channelMapper).insert(captor.capture());
        assertThat(captor.getValue().coopLevel).isEqualTo("L0");
    }

    @Test
    void duplicate_channel_is_rejected() {
        when(channelMapper.selectOne(any())).thenReturn(new ChannelPO());

        assertThatThrownBy(() -> service.createChannel(new ChannelAdminService.CreateChannelCommand(
                "WXPAY", "微信", "WX", "L0", 1, null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已存在");
    }

    @Test
    void create_source_requires_existing_channel_and_persists_scenes() {
        ChannelPO channel = new ChannelPO();
        channel.channelCode = "WXPAY";
        when(channelMapper.selectOne(any())).thenReturn(channel);
        when(readinessService.checkSource("S1")).thenReturn(List.of());

        ChannelAdminService.SourceCreateResult result = service.createSource(
                new ChannelAdminService.CreateSourceCommand("S1", "wxpay", "号源1", "T1",
                        "direct", List.of("native", "jsapi"), "CV1", "VC0001"));

        assertThat(result.status()).isEqualTo("NOT_EFFECTIVE");
        assertThat(result.readiness()).isEmpty();
        ArgumentCaptor<SourcePO> source = ArgumentCaptor.forClass(SourcePO.class);
        verify(sourceMapper).insert(source.capture());
        assertThat(source.getValue().upstreamType).isEqualTo("DIRECT");
        assertThat(source.getValue().status).isEqualTo("NOT_EFFECTIVE");
        ArgumentCaptor<SourceScenePO> scene = ArgumentCaptor.forClass(SourceScenePO.class);
        verify(sceneMapper, org.mockito.Mockito.times(2)).insert(scene.capture());
        assertThat(scene.getAllValues()).extracting(s -> s.sceneCode)
                .containsExactly("NATIVE", "JSAPI");
    }

    /** S01：source_no 为空时系统生成（SRC 前缀），返回视图携带生成号。 */
    @Test
    void create_source_generates_source_no_when_blank() {
        ChannelPO channel = new ChannelPO();
        channel.channelCode = "WXPAY";
        when(channelMapper.selectOne(any())).thenReturn(channel);
        when(sourceMapper.selectOne(any())).thenReturn(null);
        when(readinessService.checkSource(any())).thenReturn(List.of());

        ChannelAdminService.SourceCreateResult result = service.createSource(
                new ChannelAdminService.CreateSourceCommand(null, "WXPAY", "号源1", "T1",
                        null, List.of(), "CV1", "VC0001"));

        assertThat(result.sourceNo()).startsWith("SRC");
        ArgumentCaptor<SourcePO> captor = ArgumentCaptor.forClass(SourcePO.class);
        verify(sourceMapper).insert(captor.capture());
        assertThat(captor.getValue().sourceNo).isEqualTo(result.sourceNo());
    }

    /** S01：调用方显式传 source_no 兼容保留。 */
    @Test
    void create_source_keeps_explicit_source_no() {
        ChannelPO channel = new ChannelPO();
        channel.channelCode = "WXPAY";
        when(channelMapper.selectOne(any())).thenReturn(channel);
        when(sourceMapper.selectOne(any())).thenReturn(null);
        when(readinessService.checkSource("S9")).thenReturn(List.of());

        ChannelAdminService.SourceCreateResult result = service.createSource(
                new ChannelAdminService.CreateSourceCommand(" S9 ", "WXPAY", "号源1", "T1",
                        null, List.of(), "CV1", "VC0001"));

        assertThat(result.sourceNo()).isEqualTo("S9");
    }

    /** S01：重复 source_no 仍拒绝。 */
    @Test
    void create_source_rejects_duplicate_explicit_source_no() {
        ChannelPO channel = new ChannelPO();
        channel.channelCode = "WXPAY";
        when(channelMapper.selectOne(any())).thenReturn(channel);
        when(sourceMapper.selectOne(any())).thenReturn(new SourcePO());

        assertThatThrownBy(() -> service.createSource(
                new ChannelAdminService.CreateSourceCommand("S1", "WXPAY", "号源1", "T1",
                        null, List.of(), "CV1", "VC0001")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("号源编码已存在");
    }

    /** S01：缺成本版本引用/凭证引用按 §4.4 拒绝（PARAM_MISSING）。 */
    @Test
    void create_source_requires_cost_and_credential_refs() {
        assertThatThrownBy(() -> service.createSource(
                new ChannelAdminService.CreateSourceCommand("S1", "WXPAY", "号源1", "T1",
                        null, List.of(), null, "VC0001")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("四要素");

        assertThatThrownBy(() -> service.createSource(
                new ChannelAdminService.CreateSourceCommand("S1", "WXPAY", "号源1", "T1",
                        null, List.of(), "CV1", " ")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("四要素");
    }

    @Test
    void create_source_without_channel_is_rejected() {
        assertThatThrownBy(() -> service.createSource(
                new ChannelAdminService.CreateSourceCommand("S1", "NOPE", "号源1", "T1",
                        null, List.of(), "CV1", "VC0001")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("渠道不存在");
    }
}
