package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.repository.ChannelProviderRepository;
import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.model.ChannelProviderPO;
import com.pay.milipay.channel.service.impl.ChannelProviderServiceImpl;
import com.pay.milipay.common.error.BizException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** S12 / §9.12：L0 通道商主档只读服务（列表/详情，fail-closed 详情）。 */
class ChannelProviderServiceTest {

    private ChannelProviderRepository repository;
    private ChannelProviderService service;

    @BeforeEach
    void setUp() {
        repository = mock(ChannelProviderRepository.class);
        service = new ChannelProviderServiceImpl(repository);
    }

    private ChannelProviderPO po(String no, String status) {
        ChannelProviderPO po = new ChannelProviderPO();
        po.providerNo = no;
        po.providerName = "通道商-" + no;
        po.status = status;
        po.apiBaseline = "APIv3/2024-06";
        po.remark = null;
        return po;
    }

    @Test
    void listReturnsAllOrderedByProviderNo() {
        when(repository.selectList(any())).thenReturn(List.of(po("P1", "ONLINE"), po("P2", "OFFLINE")));

        List<ChannelProviderService.ProviderView> views = service.providers(null);

        assertThat(views).hasSize(2);
        assertThat(views.get(0).providerNo()).isEqualTo("P1");
        assertThat(views.get(0).apiBaseline()).isEqualTo("APIv3/2024-06");
    }

    @Test
    void listFilterNormalizesStatus() {
        when(repository.selectList(any())).thenReturn(List.of());

        service.providers(" online ");

        ArgumentCaptor<Query<ChannelProviderPO>> captor = ArgumentCaptor.forClass(Query.class);
        org.mockito.Mockito.verify(repository).selectList(captor.capture());
        // MyBatis-Plus 的 getSqlSegment 只渲染占位符，规范化后的值在 wrapper 参数表里
        assertThat(captor.getValue().getSqlSegment()).contains("status");
        assertThat(captor.getValue().toWrapper().getParamNameValuePairs().values())
                .anyMatch(v -> "ONLINE".equals(v));
    }

    @Test
    void detailReturnsView() {
        when(repository.selectOne(any())).thenReturn(po("P1", "ONLINE"));

        ChannelProviderService.ProviderView view = service.provider("P1");

        assertThat(view.providerNo()).isEqualTo("P1");
        assertThat(view.status()).isEqualTo("ONLINE");
    }

    @Test
    void detailFailsClosedOnMissing() {
        when(repository.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.provider("NOPE"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void detailRejectsBlankProviderNo() {
        assertThatThrownBy(() -> service.provider(" "))
                .isInstanceOf(BizException.class);
    }
}
