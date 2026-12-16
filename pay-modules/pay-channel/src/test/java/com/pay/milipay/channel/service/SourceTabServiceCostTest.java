package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.pay.milipay.channel.repository.CostVersionRepository;
import com.pay.milipay.channel.repository.SourceAppidRepository;
import com.pay.milipay.channel.repository.SourceCapacityRepository;
import com.pay.milipay.channel.repository.SourceHealthRepository;
import com.pay.milipay.channel.repository.SourceParamRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.channel.repository.model.CostVersionPO;
import com.pay.milipay.channel.service.impl.SourceTabServiceImpl;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** CHN-04：新成本版本生效前必须关闭旧 EFFECTIVE，避免同层多版本。 */
class SourceTabServiceCostTest {

    private final CostVersionRepository costMapper = mock(CostVersionRepository.class);
    private final SourceTabService service = new SourceTabServiceImpl(
            mock(SourceCapacityRepository.class), mock(SourceSceneRepository.class),
            mock(SourceAppidRepository.class), mock(SourceParamRepository.class),
            mock(SourceHealthRepository.class), costMapper, mock(
                    org.springframework.beans.factory.ObjectProvider.class),
            mock(com.pay.milipay.channel.service.ChannelQueryService.class),
            mock(com.pay.milipay.channel.repository.SourceRepository.class));

    @Test
    void save_cost_expires_old_effective_version_before_insert() {
        service.saveCost(new SourceTabService.CostCommand(null, "WXPAY", "SP1", "S1", "V2",
                LocalDateTime.now(), "{}", "U1", "PLATFORM"));

        verify(costMapper).update(isNull(), any());
        ArgumentCaptor<CostVersionPO> inserted = ArgumentCaptor.forClass(CostVersionPO.class);
        verify(costMapper).insert(inserted.capture());
        assertThat(inserted.getValue().status).isEqualTo("EFFECTIVE");
    }
}
