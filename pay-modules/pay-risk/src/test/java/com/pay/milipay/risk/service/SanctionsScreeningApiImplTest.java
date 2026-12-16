package com.pay.milipay.risk.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.risk.SanctionsScreeningApi;
import com.pay.milipay.risk.repository.RiskListRepository;
import com.pay.milipay.risk.repository.model.RiskListPO;
import com.pay.milipay.risk.service.impl.SanctionsScreeningApiImpl;
import java.util.List;
import org.junit.jupiter.api.Test;

/** CHN-07：名单筛查命中/HIT、异常 FAILED（不得当 CLEAR）。 */
class SanctionsScreeningApiImplTest {

    private final RiskListRepository repository = mock(RiskListRepository.class);

    @Test
    void hit_returns_masked_list_hit() {
        RiskListPO po = new RiskListPO();
        po.listType = "SANCTION";
        po.objectMask = "李*";
        po.source = "OFAC";
        when(repository.selectList(any())).thenReturn(List.of(po));

        SanctionsScreeningApi.Result result = new SanctionsScreeningApiImpl(repository)
                .screen(new SanctionsScreeningApi.Query("李四", "310101199001011234", "USER"));

        assertThat(result.status()).isEqualTo(SanctionsScreeningApi.Status.HIT);
        assertThat(result.hits()).hasSize(2);
        assertThat(result.hits().get(0).listType()).isEqualTo("SANCTION");
    }

    @Test
    void empty_result_is_clear() {
        when(repository.selectList(any())).thenReturn(List.of());

        SanctionsScreeningApi.Result result = new SanctionsScreeningApiImpl(repository)
                .screen(new SanctionsScreeningApi.Query("王五", null, "USER"));

        assertThat(result.status()).isEqualTo(SanctionsScreeningApi.Status.CLEAR);
    }

    @Test
    void repository_failure_is_failed_not_clear() {
        when(repository.selectList(any())).thenThrow(new IllegalStateException("db down"));

        SanctionsScreeningApi.Result result = new SanctionsScreeningApiImpl(repository)
                .screen(new SanctionsScreeningApi.Query("王五", null, "USER"));

        assertThat(result.status()).isEqualTo(SanctionsScreeningApi.Status.FAILED);
    }
}
