package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.repository.ChannelRepository;
import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.service.impl.ChannelAdminServiceImpl;
import com.pay.milipay.common.error.BizException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** P2-14 B3a P2-5：号源只按 owner_tenant_id 过滤，跨服务商同形 404，视图不含成本。 */
class PartnerSourceServiceTest {

    private SourceRepository sourceRepository;
    private ChannelAdminService service;

    @BeforeEach
    void setUp() {
        sourceRepository = mock(SourceRepository.class);
        service = new ChannelAdminServiceImpl(mock(ChannelRepository.class), sourceRepository,
                mock(SourceSceneRepository.class),
                mock(com.pay.milipay.channel.repository.SourceParamRepository.class),
                mock(com.pay.milipay.channel.mapper.SourceReadinessMapper.class),
                mock(SourceReadinessService.class));
    }

    @Test
    void sourcesByOwnerFiltersOwnerTenantOnly() {
        SourcePO po = source("SRC1", "OWNER1");
        when(sourceRepository.selectList(any())).thenReturn(List.of(po));

        List<ChannelAdminService.SourceView> list = service.sourcesByOwner("OWNER1");

        assertThat(list).hasSize(1);
        assertThat(list.get(0).ownerTenantId()).isEqualTo("OWNER1");
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(sourceRepository).selectList(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("owner_tenant_id");
        assertThat(captor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("OWNER1");
    }

    @Test
    void sourceViewHasNoCostField() {
        assertThat(Arrays.stream(ChannelAdminService.SourceView.class.getRecordComponents())
                .map(java.lang.reflect.RecordComponent::getName).toList())
                .noneMatch(name -> name.toLowerCase().contains("cost"));
    }

    @Test
    void sourceForOwnerCrossProviderIsSameShape404() {
        when(sourceRepository.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.sourceForOwner("OWNER1", "SRC_OTHER"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
    }

    @Test
    void blankOwnerRejectedInsteadOfListingAll() {
        assertThatThrownBy(() -> service.sourcesByOwner(" "))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
    }

    private static SourcePO source(String sourceNo, String owner) {
        SourcePO po = new SourcePO();
        po.id = 1L;
        po.sourceNo = sourceNo;
        po.ownerTenantId = owner;
        po.channelCode = "WXPAY";
        po.sourceName = "号源";
        po.status = "EFFECTIVE";
        po.remainQuota = 1000L;
        po.healthScore = 99;
        return po;
    }
}
