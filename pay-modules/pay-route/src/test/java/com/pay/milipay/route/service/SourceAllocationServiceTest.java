package com.pay.milipay.route.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.route.repository.Query;
import com.pay.milipay.route.repository.SourceAllocationRepository;
import com.pay.milipay.route.repository.SourceReservePoolRepository;
import com.pay.milipay.route.repository.model.SourceAllocationPO;
import com.pay.milipay.route.repository.model.SourceReservePoolPO;
import com.pay.milipay.route.service.impl.SourceAllocationServiceImpl;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** B-24 接线后的行为测试：规则已在 SourceAllocationRulesTest 覆盖，这里验接线与取数。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SourceAllocationServiceTest {

    @Mock private SourceAllocationRepository allocationRepository;
    @Mock private SourceReservePoolRepository poolRepository;
    @Mock private com.pay.milipay.contracts.trade.TradeQueryApi tradeQueryApi;
    @Mock private com.pay.milipay.contracts.merchant.MerchantQueryApi merchantQueryApi;
    @Mock private com.pay.milipay.route.mapper.GrantValidationMapper grantValidationMapper;

    private SourceAllocationServiceImpl service() {
        SourceAllocationServiceImpl impl =
                new SourceAllocationServiceImpl(allocationRepository, poolRepository);
        try {
            java.lang.reflect.Field f = SourceAllocationServiceImpl.class
                    .getDeclaredField("tradeQueryApi");
            f.setAccessible(true);
            f.set(impl, tradeQueryApi);
            java.lang.reflect.Field m = SourceAllocationServiceImpl.class
                    .getDeclaredField("merchantQueryApi");
            m.setAccessible(true);
            m.set(impl, merchantQueryApi);
            java.lang.reflect.Field g = SourceAllocationServiceImpl.class
                    .getDeclaredField("grantValidationMapper");
            g.setAccessible(true);
            g.set(impl, grantValidationMapper);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return impl;
    }

    /** S02：grant 三项校验的缺省绿灯桩——商户存在（直连）、类目 ACTIVE、场景已开通、归属一致。 */
    private void stubGrantEligibilityGreen() {
        when(merchantQueryApi.find(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString())).thenReturn(java.util.Optional.of(
                new com.pay.milipay.contracts.merchant.MerchantQueryApi.MerchantSnapshot(
                        "M1", "T1", null, "ACTIVE", "INDIRECT", "5411", "LOW")));
        when(grantValidationMapper.selectSourceOwner(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn("T1");
        when(grantValidationMapper.selectOpenedScenes(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(List.of("NATIVE", "MICROPAY"));
        com.pay.milipay.route.repository.model.CategoryPO category =
                new com.pay.milipay.route.repository.model.CategoryPO();
        category.categoryCode = "5411";
        category.forbidden = 0;
        category.status = "ACTIVE";
        when(grantValidationMapper.selectCategory(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(category);
    }

    private void pool(String sourceNo, long total, Integer ratio) {
        SourceReservePoolPO po = new SourceReservePoolPO();
        po.sourceNo = sourceNo;
        po.totalQuotaFen = total;
        po.reserveRatioBp = ratio;
        when(poolRepository.selectOne(any())).thenReturn(po);
    }

    @Test
    void grantWithinQuotaPersists() {
        stubGrantEligibilityGreen();
        pool("S1", 100_000L, 1000);
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        when(allocationRepository.selectOne(any())).thenReturn(null);

        SourceAllocationService.AllocationView view = service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null,
                        10_000L, "op1"));

        assertThat(view.status()).isEqualTo("ACTIVE");
        assertThat(view.allocatedFen()).isEqualTo(10_000L);
        assertThat(view.grantedBy()).isEqualTo("op1");
    }

    @Test
    void grantExceedingAllocatableReportsThreeNumbers() {
        stubGrantEligibilityGreen();
        // 本用例租户为 T2/M2：归属绿灯按 T2 对齐（号源归属与解析归属一致）
        when(grantValidationMapper.selectSourceOwner("S1")).thenReturn("T2");
        // 总额度 100000，机动 10% → 可分配 90000；已分配 85000，再要 10000 超额
        pool("S1", 100_000L, 1000);
        SourceAllocationPO used = new SourceAllocationPO();
        used.sourceNo = "S1";
        used.status = "ACTIVE";
        used.allocatedFen = 85_000L;
        when(allocationRepository.selectList(any())).thenReturn(List.of(used));

        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M2", "T2", null,
                        10_000L, "op1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已分配 85000")
                .hasMessageContaining("可分配 90000")
                .hasMessageContaining("本次申请 10000");
    }

    @Test
    void grantTwiceOnSameKeyAddsUpInsteadOfFailing() {
        stubGrantEligibilityGreen();
        pool("S1", 100_000L, 1000);
        SourceAllocationPO existing = new SourceAllocationPO();
        existing.tenantId = "T1";
        existing.sourceNo = "S1";
        existing.mchNo = "M1";
        existing.status = "ACTIVE";
        existing.allocatedFen = 5_000L;
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        when(allocationRepository.selectOne(any())).thenReturn(existing);

        SourceAllocationService.AllocationView view = service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null,
                        3_000L, "op1"));

        assertThat(view.allocatedFen()).isEqualTo(8_000L);
    }

    @Test
    void grantOnRevokedAllocationIsRejected() {
        stubGrantEligibilityGreen();
        pool("S1", 100_000L, 1000);
        SourceAllocationPO revoked = new SourceAllocationPO();
        revoked.status = "REVOKED";
        revoked.allocatedFen = 0L;
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        when(allocationRepository.selectOne(any())).thenReturn(revoked);

        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null,
                        1_000L, "op1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已回收");
    }

    @Test
    void duplicateBindingSameSceneRejected() {
        stubGrantEligibilityGreen();
        pool("S1", 100_000L, 1000);
        SourceAllocationPO bound = new SourceAllocationPO();
        bound.tenantId = "T1";
        bound.mchNo = "M1";
        bound.sourceNo = "S1";
        bound.status = "ACTIVE";
        bound.allocatedFen = 1_000L;
        // 第一次查询是 sumActiveAllocatedFen，第二次是 activeSourceNos
        List<SourceAllocationPO> boundList = new ArrayList<>(List.of(bound));
        when(allocationRepository.selectList(any())).thenReturn(boundList);

        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null,
                        1_000L, "op1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已绑定");
    }

    @Test
    void differentSourceForSameMerchantIsAllowed() {
        stubGrantEligibilityGreen();
        pool("S2", 100_000L, 1000);
        SourceAllocationPO other = new SourceAllocationPO();
        other.sourceNo = "S1";
        other.status = "ACTIVE";
        other.allocatedFen = 1_000L;
        when(allocationRepository.selectList(any())).thenReturn(List.of(other));
        when(allocationRepository.selectOne(any())).thenReturn(null);

        // 一商户可绑多号源（第 1088 行）：绑 S2 不应因已绑 S1 被拒
        SourceAllocationService.AllocationView view = service().grant(
                new SourceAllocationService.GrantCommand("S2", "M1", "T1", null,
                        1_000L, "op1"));
        assertThat(view.sourceNo()).isEqualTo("S2");
    }

    @Test
    void revokeRejectedWhenInFlightExists() {
        SourceAllocationPO active = new SourceAllocationPO();
        active.sourceNo = "S1";
        active.mchNo = "M1";
        active.tenantId = "T1";
        active.status = "ACTIVE";
        active.usedFen = 2_000L;
        when(allocationRepository.selectOne(any())).thenReturn(active);
        when(tradeQueryApi.countInFlight("T1", "M1")).thenReturn(3L);

        assertThatThrownBy(() -> service().revoke("S1", "M1", null, "清退"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("在途 3 笔")
                .hasMessageContaining("2000");
    }

    @Test
    void revokeAllowedWithoutInFlight() {
        SourceAllocationPO active = new SourceAllocationPO();
        active.sourceNo = "S1";
        active.mchNo = "M1";
        active.tenantId = "T1";
        active.status = "ACTIVE";
        active.allocatedFen = 5_000L;
        when(allocationRepository.selectOne(any())).thenReturn(active);
        when(tradeQueryApi.countInFlight("T1", "M1")).thenReturn(0L);

        SourceAllocationService.AllocationView view = service().revoke("S1", "M1", null, "清退");

        assertThat(view.status()).isEqualTo("REVOKED");
        assertThat(view.revokedAt()).isNotNull();
        assertThat(view.revokeReason()).isEqualTo("清退");
    }

    @Test
    void revokeRefusedWhenTradeDomainUnavailable() {
        SourceAllocationServiceImpl impl =
                new SourceAllocationServiceImpl(allocationRepository, poolRepository);
        SourceAllocationPO active = new SourceAllocationPO();
        active.status = "ACTIVE";
        when(allocationRepository.selectOne(any())).thenReturn(active);

        // 没有交易域就无法证明无在途 → 拒绝，不静默放行
        assertThatThrownBy(() -> impl.revoke("S1", "M1", null, "清退"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("交易域不可用");
    }

    @Test
    void saveQuotaRejectsShrinkBelowAllocated() {
        pool("S1", 100_000L, 1000);
        SourceAllocationPO active = new SourceAllocationPO();
        active.status = "ACTIVE";
        active.allocatedFen = 80_000L;
        when(allocationRepository.selectList(any())).thenReturn(List.of(active));

        // 缩到 50000 → 可分配 45000 < 已分配 80000
        assertThatThrownBy(() -> service().saveQuota("S1", 50_000L, 1000))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("新额度不足");
    }

    @Test
    void quotaViewShowsThreeNumbers() {
        pool("S1", 100_000L, 1000);
        SourceAllocationPO active = new SourceAllocationPO();
        active.status = "ACTIVE";
        active.allocatedFen = 30_000L;
        when(allocationRepository.selectList(any())).thenReturn(List.of(active));

        SourceAllocationService.QuotaView view = service().quota("S1");

        assertThat(view.allocatableFen()).isEqualTo(90_000L);
        assertThat(view.allocatedFen()).isEqualTo(30_000L);
        assertThat(view.remainingFen()).isEqualTo(60_000L);
        assertThat(view.reserveRatioBp()).isEqualTo(1000);
    }

    @Test
    void quotaFallbackToTenPercentWhenRatioMissing() {
        SourceReservePoolPO po = new SourceReservePoolPO();
        po.sourceNo = "S1";
        po.totalQuotaFen = 100_000L;
        po.reserveRatioBp = null;
        when(poolRepository.selectOne(any())).thenReturn(po);
        when(allocationRepository.selectList(any())).thenReturn(List.of());

        SourceAllocationService.QuotaView view = service().quota("S1");

        assertThat(view.reserveRatioBp()).isEqualTo(1000);
        assertThat(view.allocatableFen()).isEqualTo(90_000L);
    }

    @Test
    void grantRequiresSourceAndMerchant() {
        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand(null, "M1", "T1", null, 1L, "op")))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", null, "T1", null, 1L, "op")))
                .isInstanceOf(BizException.class);
    }

    // ===== S02：grant 三项校验收口 =====

    @Test
    void grantRejectsUnknownCategory() {
        stubGrantEligibilityGreen();
        when(grantValidationMapper.selectCategory(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(null);
        pool("S1", 100_000L, 1000);
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        when(allocationRepository.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null, 1_000L, "op")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("类目不存在或未登记");
    }

    @Test
    void grantRejectsDisabledCategory() {
        stubGrantEligibilityGreen();
        com.pay.milipay.route.repository.model.CategoryPO disabled =
                new com.pay.milipay.route.repository.model.CategoryPO();
        disabled.categoryCode = "5411";
        disabled.forbidden = 0;
        disabled.status = "DISABLED";
        when(grantValidationMapper.selectCategory(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(disabled);
        pool("S1", 100_000L, 1000);
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        when(allocationRepository.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null, 1_000L, "op")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("类目未启用");
    }

    @Test
    void grantRejectsForbiddenCategory() {
        stubGrantEligibilityGreen();
        com.pay.milipay.route.repository.model.CategoryPO forbidden =
                new com.pay.milipay.route.repository.model.CategoryPO();
        forbidden.categoryCode = "5411";
        forbidden.forbidden = 1;
        forbidden.status = "ACTIVE";
        when(grantValidationMapper.selectCategory(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(forbidden);
        pool("S1", 100_000L, 1000);
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        when(allocationRepository.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null, 1_000L, "op")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("禁入类目");
    }

    @Test
    void grantRejectsSceneNotOpenedOnSource() {
        stubGrantEligibilityGreen();
        pool("S1", 100_000L, 1000);
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        when(allocationRepository.selectOne(any())).thenReturn(null);

        // JSAPI 未在号源开通（已开通：NATIVE / MICROPAY）→ 拒绝
        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", "JSAPI",
                        1_000L, "op")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("场景未在该号源开通");
    }

    @Test
    void grantAcceptsSceneSubsetOfOpenedScenes() {
        stubGrantEligibilityGreen();
        pool("S1", 100_000L, 1000);
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        when(allocationRepository.selectOne(any())).thenReturn(null);

        SourceAllocationService.AllocationView view = service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", "NATIVE",
                        1_000L, "op"));
        assertThat(view.status()).isEqualTo("ACTIVE");
        assertThat(view.scene()).isEqualTo("NATIVE");
    }

    @Test
    void grantRejectsOwnerMismatchAsOwnerChangeAttempt() {
        stubGrantEligibilityGreen();
        // 号源归属 SP8，而按商户解析出的归属是 T1（直连回退租户）→ 试图经分配改归属，拒绝
        when(grantValidationMapper.selectSourceOwner(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn("SP8");
        pool("S1", 100_000L, 1000);
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        when(allocationRepository.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null, 1_000L, "op")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("归属变更不允许直接修改");
    }

    @Test
    void grantRejectsMerchantNotFoundFailClosed() {
        stubGrantEligibilityGreen();
        when(merchantQueryApi.find(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString())).thenReturn(java.util.Optional.empty());
        pool("S1", 100_000L, 1000);
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        when(allocationRepository.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null, 1_000L, "op")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("商户不存在");
    }

    @Test
    void grantFailClosedWhenValidationSourceMissing() throws Exception {
        // 校验数据源未装配（过渡部署）→ 拒绝分配，不静默放行
        SourceAllocationServiceImpl impl =
                new SourceAllocationServiceImpl(allocationRepository, poolRepository);
        java.lang.reflect.Field m = SourceAllocationServiceImpl.class
                .getDeclaredField("merchantQueryApi");
        m.setAccessible(true);
        m.set(impl, merchantQueryApi);

        assertThatThrownBy(() -> impl.grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null, 1_000L, "op")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("校验数据源不可用");
    }

    @Test
    void grantTripleConsistencyGuardsExistingAllocationRow() {
        stubGrantEligibilityGreen();
        pool("S1", 100_000L, 1000);
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        // 既有分配记录与本次指令不一致（模拟未来取数条件放宽/脏数据）→ 三方一致拒绝
        SourceAllocationPO dirty = new SourceAllocationPO();
        dirty.tenantId = "T1";
        dirty.sourceNo = "S1";
        dirty.mchNo = "M2";
        dirty.status = "ACTIVE";
        dirty.allocatedFen = 1_000L;
        when(allocationRepository.selectOne(any())).thenReturn(dirty);

        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null, 1_000L, "op")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不一致");
    }

    @Test
    void grantOwnerChangeOnExistingAllocationRejected() {
        stubGrantEligibilityGreen();
        pool("S1", 100_000L, 1000);
        when(allocationRepository.selectList(any())).thenReturn(List.of());
        // 既有记录归属 T9，指令租户 T1 → 归属变更不允许直改，指向迁移/换绑
        SourceAllocationPO other = new SourceAllocationPO();
        other.tenantId = "T9";
        other.sourceNo = "S1";
        other.mchNo = "M1";
        other.status = "ACTIVE";
        other.allocatedFen = 1_000L;
        when(allocationRepository.selectOne(any())).thenReturn(other);

        assertThatThrownBy(() -> service().grant(
                new SourceAllocationService.GrantCommand("S1", "M1", "T1", null, 1_000L, "op")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("归属变更不允许直接修改");
    }

    @Test
    void byMerchantRequiresTenant() {
        assertThatThrownBy(() -> service().byMerchant(null, "M1"))
                .isInstanceOf(BizException.class);
    }
}
