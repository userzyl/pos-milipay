package com.pay.milipay.route.domain.allocation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * §4.10.4（第 1081–1094 行）B-24 号源分配规则。
 *
 * <p>重点是机动池 10%、超额三数值、回收在途、改归属拒绝、三方一致、差异 1% 告警。</p>
 */
class SourceAllocationRulesTest {

    // ===== 机动池（第 1090 行）=====

    @Test
    void defaultReserveRatioIsTenPercent() {
        // 出厂 10%：1,000,000 分总额度 → 可分配 900,000 分
        assertThat(SourceAllocationRules.allocatableFen(1_000_000L, null)).isEqualTo(900_000L);
        assertThat(SourceAllocationRules.DEFAULT_RESERVE_RATIO_BP).isEqualTo(1000);
    }

    @Test
    void explicitReserveRatioRespected() {
        // 20% → 可分配 800,000
        assertThat(SourceAllocationRules.allocatableFen(1_000_000L, 2000)).isEqualTo(800_000L);
        // 0% → 全额可分配
        assertThat(SourceAllocationRules.allocatableFen(1_000_000L, 0)).isEqualTo(1_000_000L);
        // 100% → 不可分配
        assertThat(SourceAllocationRules.allocatableFen(1_000_000L, 10000)).isZero();
    }

    @Test
    void invalidReserveRatioFallsBackToDefault() {
        // 非法值不能静默放行 0%（0% 等于不留机动），一律按出厂 10%
        assertThat(SourceAllocationRules.validRatioBp(-1))
                .isEqualTo(SourceAllocationRules.DEFAULT_RESERVE_RATIO_BP);
        assertThat(SourceAllocationRules.validRatioBp(20000))
                .isEqualTo(SourceAllocationRules.DEFAULT_RESERVE_RATIO_BP);
        assertThat(SourceAllocationRules.validRatioBp(null))
                .isEqualTo(SourceAllocationRules.DEFAULT_RESERVE_RATIO_BP);
    }

    @Test
    void allocatableRoundsDownSoReserveNeverShrinks() {
        // 333 分 × 90% = 299.7 → 向下取整 299，机动池多留 0.7
        assertThat(SourceAllocationRules.allocatableFen(333L, 1000)).isEqualTo(299L);
    }

    @Test
    void zeroQuotaAllocatesNothing() {
        assertThat(SourceAllocationRules.allocatableFen(0L, 1000)).isZero();
        assertThat(SourceAllocationRules.allocatableFen(-1L, 1000)).isZero();
    }

    // ===== 超额三数值（第 1090 行）=====

    @Test
    void quotaWithinLimitPasses() {
        SourceAllocationRules.QuotaCheck check =
                SourceAllocationRules.assertQuota(500_000L, 1_000_000L, 1000, 400_000L);

        assertThat(check.exceeded()).isFalse();
        assertThat(check.allocatedFen()).isEqualTo(500_000L);
        assertThat(check.allocatableFen()).isEqualTo(900_000L);
        assertThat(check.requestedFen()).isEqualTo(400_000L);
    }

    @Test
    void quotaExceededReportsThreeNumbers() {
        // 已分配 800,000 + 申请 200,000 = 1,000,000 > 可分配 900,000
        assertThatThrownBy(() ->
                SourceAllocationRules.assertQuota(800_000L, 1_000_000L, 1000, 200_000L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已分配 800000")
                .hasMessageContaining("可分配 900000")
                .hasMessageContaining("本次申请 200000");
    }

    @Test
    void quotaExactlyAtLimitPasses() {
        // 边界：正好等于可分配额 → 通过（超额是严格大于）
        SourceAllocationRules.QuotaCheck check =
                SourceAllocationRules.assertQuota(800_000L, 1_000_000L, 1000, 100_000L);

        assertThat(check.exceeded()).isFalse();
        assertThat(check.afterGrantFen()).isEqualTo(900_000L);
    }

    @Test
    void nonPositiveRequestRejected() {
        assertThatThrownBy(() -> SourceAllocationRules.assertQuota(0L, 1_000_000L, 1000, 0L))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> SourceAllocationRules.assertQuota(0L, 1_000_000L, 1000, -1L))
                .isInstanceOf(BizException.class);
    }

    // ===== 改归属拒绝（第 1087 行）=====

    @Test
    void ownerChangeIsRejected() {
        assertThatThrownBy(() ->
                SourceAllocationRules.assertOwnerChangeNotDirect("SP001", "SP002"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("迁移")
                .hasMessageContaining("1087");
    }

    @Test
    void sameOwnerPasses() {
        SourceAllocationRules.assertOwnerChangeNotDirect("SP001", "SP001");
        SourceAllocationRules.assertOwnerChangeNotDirect("SP001", null);
    }

    // ===== 三方一致（第 1089 行）=====

    @Test
    void sourceMismatchRejected() {
        assertThatThrownBy(() -> SourceAllocationRules.assertTripleConsistent(
                "SRC1", "SRC2", "M1", "M1", true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("SRC1").hasMessageContaining("SRC2");
    }

    @Test
    void merchantMismatchRejected() {
        assertThatThrownBy(() -> SourceAllocationRules.assertTripleConsistent(
                "SRC1", "SRC1", "M1", "M2", true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("M1").hasMessageContaining("M2");
    }

    @Test
    void unboundAppidRejected() {
        assertThatThrownBy(() -> SourceAllocationRules.assertTripleConsistent(
                "SRC1", "SRC1", "M1", "M1", false))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("sub_appid");
    }

    @Test
    void consistentTriplePasses() {
        SourceAllocationRules.assertTripleConsistent("SRC1", "SRC1", "M1", "M1", true);
    }

    // ===== 回收在途（第 1091 行）=====

    @Test
    void revokeRejectedWhenInflight() {
        assertThatThrownBy(() -> SourceAllocationRules.assertRevocable(3, 150_000L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("3 笔")
                .hasMessageContaining("150000")
                .hasMessageContaining("1091");
    }

    @Test
    void revokeAllowedWhenNoInflight() {
        SourceAllocationRules.assertRevocable(0, 0L);
    }

    // ===== 差异告警（第 1092 行）=====
    // S12 零调用清理：diffExceedsThreshold / diffRatioBp / crossDatabaseReconcileStatus
    // 三个零调用函数已删除（§4.10.4 第 1092 行的视图↔路由日志跨库比对仍未实现，
    // 落地时再按需求重建纯函数）。

    // ===== 多绑（第 1088 行）=====

    @Test
    void multipleBindingsAllowed() {
        SourceAllocationRules.assertMultipleBindingsAllowed(List.of("SRC1", "SRC2"), "SRC3");
    }

    @Test
    void duplicateBindingRejected() {
        assertThatThrownBy(() ->
                SourceAllocationRules.assertMultipleBindingsAllowed(List.of("SRC1"), "SRC1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("重复分配");
    }
}
