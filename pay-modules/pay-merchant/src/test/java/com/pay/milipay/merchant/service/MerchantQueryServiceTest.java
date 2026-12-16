package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantLimitRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.SettlementAccountRepository;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.service.impl.MerchantQueryServiceImpl;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** B3C-P3-1：listBySp 只按 tenant+sp_no 返回全量商户（不筛 ACTIVE）。 */
class MerchantQueryServiceTest {

    private final MchProfileRepository profileMapper = mock(MchProfileRepository.class);
    private final SettlementAccountRepository settlementMapper =
            mock(SettlementAccountRepository.class);

    private MerchantQueryServiceImpl service() {
        return new MerchantQueryServiceImpl(profileMapper,
                settlementMapper, mock(MerchantLimitRepository.class));
    }

    @Test
    void listBySpUsesTenantOrSpNoDualBranch() {
        when(profileMapper.selectList(any())).thenReturn(List.of(
                profile("M1", "ACTIVE"), profile("M2", "SUSPENDED")));

        List<MerchantQueryApi.MerchantSnapshot> list = service().listBySp("t1", "SP1");

        assertThat(list).extracting(MerchantQueryApi.MerchantSnapshot::mchNo)
                .containsExactly("M1", "M2");
        assertThat(list).extracting(MerchantQueryApi.MerchantSnapshot::status)
                .containsExactly("ACTIVE", "SUSPENDED");
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(profileMapper).selectList(captor.capture());
        // M-01：tenant_id = mch_no，服务商查名下商户必须 tenant_id OR sp_no，不能只 AND。
        assertThat(captor.getValue().getSqlSegment()).contains("tenant_id", "sp_no", "OR");
        assertThat(captor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("t1", "SP1");
    }

    @Test
    void blankTenantOrSpReturnsEmptyWithoutQuery() {
        assertThat(service().listBySp(" ", "SP1")).isEmpty();
        assertThat(service().listBySp("t1", " ")).isEmpty();
        verifyNoInteractions(profileMapper);
    }

    @Test
    void findPrimaryByTenantIsFailClosedForMultiMerchantTenant() {
        when(profileMapper.selectList(any())).thenReturn(List.of(
                profile("M1", "ACTIVE"), profile("M2", "ACTIVE")));
        assertThat(service().findPrimaryByTenant("t1")).isEmpty();

        when(profileMapper.selectList(any())).thenReturn(List.of(profile("M1", "ACTIVE")));
        assertThat(service().findPrimaryByTenant("t1")).isPresent()
                .get().extracting(MerchantQueryApi.MerchantSnapshot::mchNo).isEqualTo("M1");
        assertThat(service().findPrimaryByTenant(" ")).isEmpty();
    }

    @Test
    void payoutAccountValidRequiresEffectiveStatus() {
        when(settlementMapper.selectCount(any())).thenReturn(1L);

        assertThat(service().payoutAccountValid("t1", "****1234")).isTrue();
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(settlementMapper).selectCount(captor.capture());
        // F09：PENDING/DISABLED 账户不得视为可打款账户。
        assertThat(captor.getValue().getSqlSegment()).contains("status");
        assertThat(captor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("EFFECTIVE");
        assertThat(service().payoutAccountValid("t1", " ")).isFalse();
    }

    @Test
    void hasExpiredQualificationDetectsExpiredRowAndDefaultsFalse() {
        // 39 号清单遗留 4（§6.12.3 过期处置）：存在任一 EXPIRED 资质即 true（保守口径）
        MerchantQueryServiceImpl svc = service();
        var qualificationMapper = mock(com.pay.milipay.merchant.repository.MerchantQualificationRepository.class);
        org.springframework.test.util.ReflectionTestUtils.setField(
                svc, "merchantQualificationRepository", qualificationMapper);
        when(qualificationMapper.selectCount(any())).thenReturn(1L);

        assertThat(svc.hasExpiredQualification("t1", "M1")).isTrue();
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(qualificationMapper).selectCount(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("status");
        assertThat(captor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("EXPIRED");

        // 无 EXPIRED 行 → false
        when(qualificationMapper.selectCount(any())).thenReturn(0L);
        assertThat(svc.hasExpiredQualification("t1", "M1")).isFalse();

        // 仓库未装配/入参缺失 → 默认 false（不误杀正常交易）
        assertThat(service().hasExpiredQualification("t1", "M1")).isFalse();
        assertThat(svc.hasExpiredQualification(" ", "M1")).isFalse();
    }

    private static MchProfilePO profile(String mchNo, String status) {
        MchProfilePO po = new MchProfilePO();
        po.mchNo = mchNo;
        po.tenantId = "t1";
        po.spNo = "SP1";
        po.status = status;
        po.entryMode = "INDIRECT";
        po.categoryCode = "C1";
        po.riskLevel = "L1";
        return po;
    }
}
