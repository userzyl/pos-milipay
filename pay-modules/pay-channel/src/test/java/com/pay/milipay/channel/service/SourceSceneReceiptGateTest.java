package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.repository.model.SourceScenePO;
import com.pay.milipay.channel.service.impl.SourceTabServiceImpl;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.crypto.SecretCipher;
import java.time.LocalDateTime;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * F14 ①②：没有渠道回执不能开通；开通场景必须在该渠道能力矩阵内。
 */
class SourceSceneReceiptGateTest {

    private SourceSceneRepository sceneMapper;
    private SourceRepository sourceRepository;
    private ChannelQueryService channelQueryService;
    private SourceTabService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        sceneMapper = mock(SourceSceneRepository.class);
        sourceRepository = mock(SourceRepository.class);
        channelQueryService = mock(ChannelQueryService.class);
        ObjectProvider<SecretCipher> cipherProvider = mock(ObjectProvider.class);
        service = new SourceTabServiceImpl(
                mock(com.pay.milipay.channel.repository.SourceCapacityRepository.class),
                sceneMapper,
                mock(com.pay.milipay.channel.repository.SourceAppidRepository.class),
                mock(com.pay.milipay.channel.repository.SourceParamRepository.class),
                mock(com.pay.milipay.channel.repository.SourceHealthRepository.class),
                mock(com.pay.milipay.channel.repository.CostVersionRepository.class),
                cipherProvider, channelQueryService, sourceRepository);
        SourcePO source = new SourcePO();
        source.sourceNo = "S1";
        source.channelCode = "WXPAY";
        when(sourceRepository.selectOne(any())).thenReturn(source);
        when(channelQueryService.capabilities("WXPAY")).thenReturn(Set.of("NATIVE"));
    }

    private static SourceTabService.SceneCommand scene(Integer opened, String receiptNo,
                                                       String sceneCode) {
        return new SourceTabService.SceneCommand(null, "S1", "SP1", sceneCode, opened, receiptNo,
                LocalDateTime.now().plusYears(1));
    }

    /**
     * §4.3 三态（需求变更）：未给回执时不再拒绝，而是落"已申请待回执"，
     * 且 opened=0——待回执不得显示为已开通，也不得进路由候选集。
     */
    @Test
    void openedSceneWithoutReceiptIsPendingReceipt() {
        service.saveScene(scene(1, null, "NATIVE"));

        org.mockito.ArgumentCaptor<SourceScenePO> captor =
                org.mockito.ArgumentCaptor.forClass(SourceScenePO.class);
        verify(sceneMapper).insert(captor.capture());
        SourceScenePO saved = captor.getValue();
        assertThat(saved.opened).isZero();
        assertThat(saved.applyStatus).isEqualTo("APPLIED_PENDING_RECEIPT");
        assertThat(saved.receiptNo).isNull();
    }

    @Test
    void openedSceneOutsideChannelCapabilityIsRejected() {
        assertThatThrownBy(() -> service.saveScene(scene(1, "RCPT1", "JSAPI")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("渠道不支持该场景");
        verify(sceneMapper, never()).insert(any(SourceScenePO.class));
    }

    @Test
    void openedSceneWithReceiptAndCapabilityIsPersistedAsOpened() {
        service.saveScene(scene(1, "RCPT1", "NATIVE"));

        org.mockito.ArgumentCaptor<SourceScenePO> captor =
                org.mockito.ArgumentCaptor.forClass(SourceScenePO.class);
        verify(sceneMapper).insert(captor.capture());
        assertThat(captor.getValue().applyStatus).isEqualTo("OPENED");
        assertThat(captor.getValue().receiptNo).isEqualTo("RCPT1");
    }

    @Test
    void unopenedSceneDoesNotRequireReceipt() {
        service.saveScene(scene(0, null, "NATIVE"));

        org.mockito.ArgumentCaptor<SourceScenePO> captor =
                org.mockito.ArgumentCaptor.forClass(SourceScenePO.class);
        verify(sceneMapper).insert(captor.capture());
        assertThat(captor.getValue().applyStatus).isEqualTo("NONE");
    }
}
