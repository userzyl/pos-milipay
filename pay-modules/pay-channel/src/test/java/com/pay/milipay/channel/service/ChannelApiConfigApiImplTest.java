package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.repository.ChannelApiConfigRepository;
import com.pay.milipay.channel.repository.model.ChannelApiConfigPO;
import com.pay.milipay.channel.service.impl.ChannelApiConfigApiImpl;
import org.junit.jupiter.api.Test;

/** TRD-08：场景接口地址只来自 mapper.xml 查询结果，适配器不硬编码。 */
class ChannelApiConfigApiImplTest {

    private final ChannelApiConfigRepository repository = mock(ChannelApiConfigRepository.class);

    @Test
    void endpoint_is_looked_up_by_upper_case_scene() {
        ChannelApiConfigPO po = new ChannelApiConfigPO();
        po.channelCode = "WXPAY";
        po.sceneCode = "NATIVE";
        po.apiPath = "/v3/pay/transactions/native";
        po.httpMethod = "POST";
        when(repository.selectEnabledByChannel("WXPAY")).thenReturn(java.util.List.of(po));

        ChannelApiConfigApiImpl api = new ChannelApiConfigApiImpl(repository);

        assertThat(api.endpoint("wxpay", "native")).get()
                .extracting(com.pay.milipay.contracts.channel.ChannelApiConfigApi.Endpoint::apiPath)
                .isEqualTo("/v3/pay/transactions/native");
        assertThat(api.endpoint("WXPAY", "H5")).isEmpty();
    }
}
