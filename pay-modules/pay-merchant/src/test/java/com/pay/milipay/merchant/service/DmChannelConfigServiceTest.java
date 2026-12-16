package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.merchant.controller.dto.DmChannelConfigView;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.DmChannelConfigRepository;
import com.pay.milipay.merchant.repository.model.DirectProfilePO;
import com.pay.milipay.merchant.repository.model.DmChannelConfigPO;
import com.pay.milipay.merchant.service.impl.DmChannelConfigServiceImpl;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** 直连渠道配置：多渠道、版本化字段、密钥只回掩码、留空不覆盖、参数校验。 */
@ExtendWith(MockitoExtension.class)
class DmChannelConfigServiceTest {

    @Mock
    private DmChannelConfigRepository configRepository;

    @Mock
    private DirectProfileRepository directRepository;

    private DmChannelConfigServiceImpl service;
    private DirectProfilePO direct;

    @BeforeEach
    void setUp() {
        service = new DmChannelConfigServiceImpl(configRepository, directRepository);
        direct = new DirectProfilePO();
        direct.tenantId = "T001";
        direct.mchNo = "DM20260001";
        direct.channelCode = "WXPAY";
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private DmChannelConfigPO existingWechat() {
        DmChannelConfigPO po = new DmChannelConfigPO();
        po.id = 7L;
        po.tenantId = "T001";
        po.mchNo = "DM20260001";
        po.channelCode = "WXPAY";
        po.configVersion = "V3";
        po.configJson = "{\"mchid\":\"1900000109\",\"appid\":\"wx1234567890abcd\","
                + "\"api_v3_key\":\"sk_live_abcd1234\",\"private_key\":\"MIIEvQIBADANBg\"}";
        po.version = 1;
        return po;
    }

    @Test
    void get_masksAllSecretFields_andMarksReady() {
        when(directRepository.selectOne(any())).thenReturn(direct);
        when(configRepository.selectList(any())).thenReturn(List.of(existingWechat()));

        DmChannelConfigView view = service.get("DM20260001");

        assertThat(view.mchNo()).isEqualTo("DM20260001");
        assertThat(view.configs()).hasSize(1);
        DmChannelConfigView.Item item = view.configs().get(0);
        assertThat(item.channelCode()).isEqualTo("WXPAY");
        assertThat(item.configVersion()).isEqualTo("V3");
        assertThat(item.ready()).isTrue();
        assertThat(item.config().get("api_v3_key")).isEqualTo("sk_****1234");
        assertThat(item.config().get("private_key")).isEqualTo("sk_****ANBg");
        assertThat(item.config().get("appid")).isEqualTo("wx1234567890abcd");
        assertThat(item.config().toString()).doesNotContain("abcd1234");
    }

    @Test
    void get_returnsEmptyListWhenNoConfig() {
        when(directRepository.selectOne(any())).thenReturn(direct);
        when(configRepository.selectList(any())).thenReturn(List.of());

        DmChannelConfigView view = service.get("DM20260001");

        assertThat(view.configs()).isEmpty();
    }

    @Test
    void save_blankSecret_keepsExistingSecret_andUpdatesPlainFields() {
        DmChannelConfigPO existing = existingWechat();
        when(directRepository.selectOne(any())).thenReturn(direct);
        when(configRepository.selectOne(any())).thenReturn(existing);
        when(configRepository.selectList(any())).thenReturn(List.of(existing));

        Map<String, String> config = new LinkedHashMap<>();
        config.put("mchid", "1900000999");
        config.put("appid", "wx1234567890abcd");
        config.put("api_v3_key", "");
        config.put("private_key", "");
        DmChannelConfigView view = service.save(new DmChannelConfigService.SaveCommand(
                "DM20260001", "WXPAY", "V3", config, "ops"));

        assertThat(existing.configJson).contains("sk_live_abcd1234");
        assertThat(existing.configJson).contains("1900000999");
        assertThat(existing.configVersion).isEqualTo("V3");
        verify(configRepository).updateById(existing);
        verify(configRepository, never()).insert(any());
        assertThat(view.configs().get(0).config().get("api_v3_key")).isEqualTo("sk_****1234");
    }

    @Test
    void save_newChannel_insertsRow() {
        when(directRepository.selectOne(any())).thenReturn(direct);
        when(configRepository.selectOne(any())).thenReturn(null);
        when(configRepository.selectList(any())).thenReturn(List.of());

        Map<String, String> config = new LinkedHashMap<>();
        config.put("app_id", "2021000000000001");
        config.put("private_key", "MIIEvQIBADANBgAlipay");
        config.put("alipay_public_key", "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8A");
        service.save(new DmChannelConfigService.SaveCommand(
                "DM20260001", "ALIPAY", "RSA2", config, "ops"));

        verify(configRepository).insert(any(DmChannelConfigPO.class));
        verify(configRepository, never()).updateById(any());
    }

    @Test
    void save_rejectsNonHttpsNotifyAndUnknownChannel() {
        Map<String, String> config = Map.of("notify_url", "http://cb.example.com/notify");
        assertThatThrownBy(() -> service.save(new DmChannelConfigService.SaveCommand(
                "DM20260001", "WXPAY", "V3", config, "ops")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("https://");

        assertThatThrownBy(() -> service.save(new DmChannelConfigService.SaveCommand(
                "DM20260001", "UNKNOWN_CHANNEL", "V1", Map.of("appid", "abc12345"), "ops")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("channel_code");
    }

    @Test
    void delete_byChannel_removesExisting() {
        DmChannelConfigPO existing = existingWechat();
        when(directRepository.selectOne(any())).thenReturn(direct);
        when(configRepository.selectOne(any())).thenReturn(existing);

        service.delete("DM20260001", "WXPAY", "ops");

        verify(configRepository).deleteById(7L);
    }
}
