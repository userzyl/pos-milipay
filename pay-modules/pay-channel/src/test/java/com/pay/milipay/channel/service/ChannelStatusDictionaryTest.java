package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.channel.repository.ChannelCapabilityRepository;
import com.pay.milipay.channel.repository.ChannelMaintainWindowRepository;
import com.pay.milipay.channel.repository.ChannelRepository;
import com.pay.milipay.channel.repository.CostVersionRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.channel.repository.model.ChannelPO;
import com.pay.milipay.channel.service.impl.ChannelAdminServiceImpl;
import com.pay.milipay.channel.service.impl.ChannelQueryServiceImpl;
import com.pay.milipay.common.error.BizException;
import org.junit.jupiter.api.Test;

/**
 * B6B-P2-1：渠道状态唯一字典 ONLINE/OFFLINE/MAINTAIN（02/26 T-22、V2 DDL），
 * 与 routable 判定全链路一致；上线后必须可路由。
 */
class ChannelStatusDictionaryTest {

    private final ChannelRepository channelMapper = mock(ChannelRepository.class);

    private ChannelPO channel(String status) {
        ChannelPO po = new ChannelPO();
        po.id = 1L;
        po.channelCode = "WXPAY";
        po.channelName = "微信支付";
        po.channelType = "WX";
        po.coopLevel = "L0";
        po.status = status;
        po.sortNo = 1;
        return po;
    }

    private ChannelAdminService admin() {
        return new ChannelAdminServiceImpl(channelMapper, mock(SourceRepository.class),
                mock(SourceSceneRepository.class),
                mock(com.pay.milipay.channel.repository.SourceParamRepository.class),
                mock(com.pay.milipay.channel.mapper.SourceReadinessMapper.class),
                mock(SourceReadinessService.class));
    }

    private ChannelQueryService query() {
        return new ChannelQueryServiceImpl(channelMapper, mock(SourceRepository.class),
                mock(SourceSceneRepository.class), mock(ChannelCapabilityRepository.class),
                mock(CostVersionRepository.class), mock(ChannelMaintainWindowRepository.class),
                mock(com.pay.milipay.channel.service.impl.CapacityReservationApiImpl.class),
                mock(CapacityReservationService.class), new ObjectMapper());
    }

    @Test
    void accepts_online_offline_maintain_dictionary_only() {
        ChannelPO po = channel("OFFLINE");
        when(channelMapper.selectOne(any())).thenReturn(po);
        when(channelMapper.selectById(1L)).thenReturn(po);

        // 合法三态均可写入。
        assertThat(admin().changeChannelStatus("WXPAY", "ONLINE").status()).isEqualTo("ONLINE");
        assertThat(admin().changeChannelStatus("WXPAY", "MAINTAIN").status()).isEqualTo("MAINTAIN");
        assertThat(admin().changeChannelStatus("WXPAY", "OFFLINE").status()).isEqualTo("OFFLINE");

        // 旧字典 ACTIVE/DISABLED 不再是合法入参。
        assertThatThrownBy(() -> admin().changeChannelStatus("WXPAY", "ACTIVE"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
        assertThatThrownBy(() -> admin().changeChannelStatus("WXPAY", "DISABLED"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
    }

    @Test
    void online_after_status_change_is_routable() {
        ChannelPO po = channel("OFFLINE");
        when(channelMapper.selectOne(any())).thenReturn(po);
        when(channelMapper.selectById(1L)).thenReturn(po);

        assertThat(query().routable("WXPAY")).isFalse();
        admin().changeChannelStatus("WXPAY", "ONLINE");
        assertThat(query().routable("WXPAY")).isTrue();

        admin().changeChannelStatus("WXPAY", "MAINTAIN");
        assertThat(query().routable("WXPAY")).isFalse();
        admin().changeChannelStatus("WXPAY", "OFFLINE");
        assertThat(query().routable("WXPAY")).isFalse();
    }
}
