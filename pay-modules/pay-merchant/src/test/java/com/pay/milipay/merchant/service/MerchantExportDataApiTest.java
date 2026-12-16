package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.contracts.govern.ExportDataApi;
import com.pay.milipay.merchant.repository.RateVersionRepository;
import com.pay.milipay.merchant.repository.model.RateVersionPO;
import com.pay.milipay.merchant.service.impl.MerchantExportDataApi;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** B6A-P2-1：服务商保证金、商户风险等级与生效费率、以及 limit 截断。 */
class MerchantExportDataApiTest {

    private final MerchantAdminService service = mock(MerchantAdminService.class);
    private final RateVersionRepository rates = mock(RateVersionRepository.class);
    private final MerchantExportDataApi api = new MerchantExportDataApi(service, rates);

    private MerchantAdminService.MchView mch(String mchNo) {
        return new MerchantAdminService.MchView(1L, mchNo, "T1", "商户-" + mchNo, "SP1",
                "INDIRECT", "C1", "ACTIVE", "L2", null, null, null);
    }

    private RateVersionPO rate(String mchNo, int rateBp) {
        RateVersionPO po = new RateVersionPO();
        po.tenantId = "T1";
        po.mchNo = mchNo;
        po.versionNo = "RV-" + mchNo;
        po.rateBp = rateBp;
        po.effectiveFrom = LocalDateTime.now().minusDays(1);
        po.status = "EFFECTIVE";
        return po;
    }

    @Test
    void serviceProviderRowsCarryGuaranteeAmount() {
        MerchantAdminService.SpView sp = new MerchantAdminService.SpView(1L, "SP1", "T1", "服务商",
                "ENABLED", 1, null, 500_000L, "138****0000");
        when(service.serviceProviders(any(), any(), anyInt(), anyInt()))
                .thenReturn(PageResult.of(List.of(sp), 1, false));

        Map<String, Object> row = api.rows(ExportDataApi.SERVICE_PROVIDERS, Map.of(), 10).get(0);

        assertThat(row.keySet()).containsExactly("sp_no", "sp_name", "tenant_id", "status",
                "agent_level", "parent_sp_no", "guarantee_amount");
        assertThat(row.get("guarantee_amount")).isEqualTo(500_000L);
    }

    @Test
    void merchantRowsCarryRiskLevelAndEffectiveRate() {
        when(service.merchantPage(any(), any(), anyInt(), anyInt()))
                .thenReturn(PageResult.of(List.of(mch("M1")), 1, false));
        when(rates.selectList(any())).thenReturn(List.of(rate("M1", 38)));

        Map<String, Object> row = api.rows(ExportDataApi.MERCHANTS, Map.of(), 10).get(0);

        assertThat(row.keySet()).containsExactly("mch_no", "mch_name", "tenant_id", "sp_no",
                "status", "risk_level", "entry_mode", "category_code", "rate_version_no", "rate_bp");
        assertThat(row.get("risk_level")).isEqualTo("L2");
        assertThat(row.get("rate_version_no")).isEqualTo("RV-M1");
        assertThat(row.get("rate_bp")).isEqualTo(38);
    }

    @Test
    void rowsAreTruncatedToLimit() {
        when(service.merchantPage(any(), any(), anyInt(), anyInt()))
                .thenReturn(PageResult.of(List.of(mch("M1"), mch("M2"), mch("M3")), 3, true));
        when(rates.selectList(any())).thenReturn(List.of());

        assertThat(api.rows(ExportDataApi.MERCHANTS, Map.of(), 2)).hasSize(2);
    }
}
