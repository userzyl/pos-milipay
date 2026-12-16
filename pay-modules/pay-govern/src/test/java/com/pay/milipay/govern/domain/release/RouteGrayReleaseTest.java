package com.pay.milipay.govern.domain.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import org.junit.jupiter.api.Test;

/**
 * §8.4（第 2344 行）B-25 灰度放量与一键回退。
 *
 * <p>核心断言是"<b>任何时刻都能退回去</b>"：只有灰度没有回退等于只减速不刹车。</p>
 */
class RouteGrayReleaseTest {

    @Test
    void fourStagesAreOneTenFiftyFull() {
        assertThat(RouteGrayRelease.STAGES_BP).containsExactly(100, 1000, 5000, 10000);
        assertThat(RouteGrayRelease.firstStageBp()).isEqualTo(100);
    }

    @Test
    void promoteWalksAllFourStages() {
        int stage = RouteGrayRelease.firstStageBp();
        stage = RouteGrayRelease.promote(stage, 1000, RouteGrayRelease.Status.RUNNING);
        stage = RouteGrayRelease.promote(stage, 5000, RouteGrayRelease.Status.RUNNING);
        stage = RouteGrayRelease.promote(stage, 10000, RouteGrayRelease.Status.RUNNING);

        assertThat(stage).isEqualTo(10000);
        assertThat(RouteGrayRelease.completed(stage, RouteGrayRelease.Status.RUNNING)).isTrue();
    }

    @Test
    void skippingStagesRejected() {
        // 1% 直接跳 50% 等于跳过观察期
        assertThatThrownBy(() -> RouteGrayRelease.promote(
                100, 5000, RouteGrayRelease.Status.RUNNING))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("逐档");
    }

    @Test
    void promoteAfterFullRejected() {
        assertThatThrownBy(() -> RouteGrayRelease.promote(
                10000, 10000, RouteGrayRelease.Status.RUNNING))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已达全量");
    }

    @Test
    void promoteRequiresRunningStatus() {
        assertThatThrownBy(() -> RouteGrayRelease.promote(
                100, 1000, RouteGrayRelease.Status.DRAFT))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("RUNNING");
    }

    @Test
    void invalidStageRejected() {
        assertThatThrownBy(() -> RouteGrayRelease.assertValidStage(300))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("档位");
    }

    @Test
    void nextStageAtFullIsNull() {
        assertThat(RouteGrayRelease.nextStage(10000)).isNull();
        assertThat(RouteGrayRelease.nextStage(100)).isEqualTo(1000);
    }

    // ===== 一键回退 =====

    @Test
    void rollbackAllowedWhileRunning() {
        RouteGrayRelease.assertRollbackAllowed(RouteGrayRelease.Status.RUNNING, "REL-000");
        assertThat(RouteGrayRelease.rollbackReady(RouteGrayRelease.Status.RUNNING, "REL-000"))
                .isTrue();
    }

    @Test
    void rollbackAllowedAfterFull() {
        // 全量后也必须能退——"只有灰度没有回退，等于只减速不刹车"
        RouteGrayRelease.assertRollbackAllowed(RouteGrayRelease.Status.COMPLETED, "REL-000");
        assertThat(RouteGrayRelease.rollbackReady(RouteGrayRelease.Status.COMPLETED, "REL-000"))
                .isTrue();
    }

    @Test
    void rollbackRejectedWithoutPreviousRelease() {
        assertThatThrownBy(() -> RouteGrayRelease.assertRollbackAllowed(
                RouteGrayRelease.Status.RUNNING, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("回退目标");
        assertThatThrownBy(() -> RouteGrayRelease.assertRollbackAllowed(
                RouteGrayRelease.Status.RUNNING, " "))
                .isInstanceOf(BizException.class);
    }

    @Test
    void rollbackRejectedForDraft() {
        assertThatThrownBy(() -> RouteGrayRelease.assertRollbackAllowed(
                RouteGrayRelease.Status.DRAFT, "REL-000"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无需回退");
    }

    @Test
    void rollbackRejectedTwice() {
        assertThatThrownBy(() -> RouteGrayRelease.assertRollbackAllowed(
                RouteGrayRelease.Status.ROLLED_BACK, "REL-000"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("重复回退");
    }

    @Test
    void rolledBackCannotPromote() {
        // 回退说明该版本有问题，直接续放等于绕过复核
        assertThatThrownBy(() ->
                RouteGrayRelease.assertCanPromoteAfterRollback(RouteGrayRelease.Status.ROLLED_BACK))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("重新发起灰度");
    }

    @Test
    void runningCanPromote() {
        RouteGrayRelease.assertCanPromoteAfterRollback(RouteGrayRelease.Status.RUNNING);
    }

    @Test
    void completedOnlyWhenFullAndRunning() {
        assertThat(RouteGrayRelease.completed(10000, RouteGrayRelease.Status.RUNNING)).isTrue();
        assertThat(RouteGrayRelease.completed(5000, RouteGrayRelease.Status.RUNNING)).isFalse();
        assertThat(RouteGrayRelease.completed(10000, RouteGrayRelease.Status.ROLLED_BACK)).isFalse();
    }

    @Test
    void rollbackReadyFalseForTerminalStates() {
        assertThat(RouteGrayRelease.rollbackReady(RouteGrayRelease.Status.DRAFT, "REL-000")).isFalse();
        assertThat(RouteGrayRelease.rollbackReady(RouteGrayRelease.Status.ROLLED_BACK, "REL-000"))
                .isFalse();
    }
}
