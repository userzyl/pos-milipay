package com.pay.milipay.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import org.junit.jupiter.api.Test;

/** §3.11.6 B-14：五步顺序、幂等键、失败中间态、退避与"主体必有管理员"。 */
class ProvisionOrchestrationTest {

    @Test
    void businessKeyIsSceneOwnerTypeOwnerNo() {
        assertThat(ProvisionOrchestration.businessKey(
                ProvisionOrchestration.Scene.TENANT_OPEN, "SP", "SP001"))
                .isEqualTo("TENANT_OPEN:SP:SP001");
    }

    @Test
    void businessKeyRejectsMissing() {
        assertThatThrownBy(() -> ProvisionOrchestration.businessKey(null, "SP", "SP001"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> ProvisionOrchestration.businessKey(
                ProvisionOrchestration.Scene.TENANT_OPEN, null, "SP001"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void nextStartsAtOwner() {
        assertThat(ProvisionOrchestration.next(
                ProvisionOrchestration.Scene.TENANT_OPEN, null))
                .isEqualTo(ProvisionOrchestration.Step.OWNER);
    }

    @Test
    void nextWalksFiveSteps() {
        ProvisionOrchestration.Scene scene = ProvisionOrchestration.Scene.TENANT_OPEN;

        assertThat(ProvisionOrchestration.next(scene, ProvisionOrchestration.Step.OWNER))
                .isEqualTo(ProvisionOrchestration.Step.ACCOUNT);
        assertThat(ProvisionOrchestration.next(scene, ProvisionOrchestration.Step.ACCOUNT))
                .isEqualTo(ProvisionOrchestration.Step.ROLE);
        assertThat(ProvisionOrchestration.next(scene, ProvisionOrchestration.Step.ROLE))
                .isEqualTo(ProvisionOrchestration.Step.SCOPE);
        assertThat(ProvisionOrchestration.next(scene, ProvisionOrchestration.Step.SCOPE))
                .isEqualTo(ProvisionOrchestration.Step.TOKEN);
        assertThat(ProvisionOrchestration.next(scene, ProvisionOrchestration.Step.TOKEN))
                .isNull();
    }

    @Test
    void directOpenStopsAtScope() {
        // 第 643 行：直连开通只到"授 DIRECT_MERCHANT 域"，没有首登令牌一步
        ProvisionOrchestration.Scene scene = ProvisionOrchestration.Scene.DIRECT_OPEN;

        assertThat(ProvisionOrchestration.next(scene, ProvisionOrchestration.Step.SCOPE)).isNull();
        assertThat(ProvisionOrchestration.completed(scene, ProvisionOrchestration.Step.SCOPE))
                .isTrue();
    }

    @Test
    void completedOnlyAtLastStep() {
        assertThat(ProvisionOrchestration.completed(
                ProvisionOrchestration.Scene.TENANT_OPEN, ProvisionOrchestration.Step.SCOPE))
                .isFalse();
        assertThat(ProvisionOrchestration.completed(
                ProvisionOrchestration.Scene.TENANT_OPEN, ProvisionOrchestration.Step.TOKEN))
                .isTrue();
    }

    @Test
    void skippingStepsIsRejected() {
        assertThatThrownBy(() -> ProvisionOrchestration.assertInOrder(
                ProvisionOrchestration.Scene.TENANT_OPEN,
                ProvisionOrchestration.Step.OWNER, ProvisionOrchestration.Step.ROLE))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("顺序");
    }

    @Test
    void inOrderPasses() {
        ProvisionOrchestration.assertInOrder(ProvisionOrchestration.Scene.TENANT_OPEN,
                ProvisionOrchestration.Step.ACCOUNT, ProvisionOrchestration.Step.ACCOUNT);
    }

    @Test
    void failureKeepsObservableIntermediateState() {
        // 关键：不能谎报 ACTIVE，也不能假装"不存在"
        assertThat(ProvisionOrchestration.ownerStatusOnFailure()).isEqualTo("PROVISIONING");
        assertThat(ProvisionOrchestration.ownerStatusOnSuccess()).isEqualTo("ACTIVE");
    }

    @Test
    void provisioningOwnerCannotLogin() {
        // 第 653 行验收要点 7：租户开通失败后不可见、不可登录
        assertThat(ProvisionOrchestration.loginAllowed("PROVISIONING")).isFalse();
        assertThat(ProvisionOrchestration.loginAllowed("ACTIVE")).isTrue();
        assertThat(ProvisionOrchestration.loginAllowed(null)).isFalse();
    }

    @Test
    void retryDelayBacksOffAndCaps() {
        assertThat(ProvisionOrchestration.retryDelayMinutes(0)).isEqualTo(1);
        assertThat(ProvisionOrchestration.retryDelayMinutes(1)).isEqualTo(2);
        assertThat(ProvisionOrchestration.retryDelayMinutes(2)).isEqualTo(4);
        assertThat(ProvisionOrchestration.retryDelayMinutes(3)).isEqualTo(8);
        assertThat(ProvisionOrchestration.retryDelayMinutes(4)).isEqualTo(16);
        assertThat(ProvisionOrchestration.retryDelayMinutes(5)).isEqualTo(30);
        assertThat(ProvisionOrchestration.retryDelayMinutes(99)).isEqualTo(30);
    }

    @Test
    void activeOwnerWithoutAdminIsDefect() {
        // 第 584 行"主体必有管理员"
        assertThatThrownBy(() -> ProvisionOrchestration.assertAdminPresent("ACTIVE", 0))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("管理员为空");
    }

    @Test
    void provisioningOwnerWithoutAdminIsNotDefectYet() {
        // 中间态允许暂时没有管理员，这正是重试要补的
        ProvisionOrchestration.assertAdminPresent("PROVISIONING", 0);
        ProvisionOrchestration.assertAdminPresent("ACTIVE", 1);
    }
}
