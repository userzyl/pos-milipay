package com.pay.milipay.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** §3.11.2 B-13：账号八类生命周期动作的关键约束。 */
class AccountLifecycleTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Test
    void createRequiresRole() {
        assertThatThrownBy(() -> AccountLifecycle.assertCreateAllowed(
                "U1", "op01", "PLATFORM", List.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无角色建号");
    }

    @Test
    void createRejectsBlankRoleList() {
        assertThatThrownBy(() -> AccountLifecycle.assertCreateAllowed(
                "U1", "op01", "PLATFORM", List.of(" ")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void platformCreatorCannotCreateSelf() {
        // 第 590 行：创建人与被创建人不得为同一人（平台岗）
        assertThatThrownBy(() -> AccountLifecycle.assertCreateAllowed(
                "U1", "U1", "PLATFORM", List.of("ADMIN")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不得为同一人");
    }

    @Test
    void merchantCreatorMayCreateSelfLoginName() {
        // 只约束平台岗；商户管理员新建同名账号仍由"手机号全局唯一"等规则另行约束
        AccountLifecycle.assertCreateAllowed("U1", "U1", "MCH", List.of("MCH_ADMIN"));
    }

    @Test
    void createRequiresLoginNameAndOwner() {
        assertThatThrownBy(() -> AccountLifecycle.assertCreateAllowed(
                "U1", " ", "PLATFORM", List.of("ADMIN")))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> AccountLifecycle.assertCreateAllowed(
                "U1", "op01", null, List.of("ADMIN")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void editCannotChangeLoginName() {
        assertThatThrownBy(() -> AccountLifecycle.assertEditable(
                "op01", "op02", "PLATFORM", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("登录名不可编辑");
    }

    @Test
    void editCannotChangeOwner() {
        assertThatThrownBy(() -> AccountLifecycle.assertEditable(
                "op01", null, "PLATFORM", "MCH"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("所属主体不可编辑");
    }

    @Test
    void editAllowedFieldsPass() {
        AccountLifecycle.assertEditable("op01", "op01", "PLATFORM", "PLATFORM");
        AccountLifecycle.assertEditable("op01", null, "PLATFORM", null);
    }

    @Test
    void mobileChangeRequiresVerification() {
        assertThatThrownBy(() -> AccountLifecycle.assertMobileChangeVerified(false))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("短信验证");
        AccountLifecycle.assertMobileChangeVerified(true);
    }

    @Test
    void disableRequiresReason() {
        assertThatThrownBy(() -> AccountLifecycle.assertDisableReason(" "))
                .isInstanceOf(BizException.class);
    }

    @Test
    void disableBumpsTokenVersion() {
        // 第 592、599 行：只改 status 不升版本 = 停用等于没停
        assertThat(AccountLifecycle.nextTokenVersionOnDisable(3)).isEqualTo(4);
    }

    @Test
    void disableRejectedWithoutHandoverTarget() {
        // 第 652 行验收要点 6
        assertThatThrownBy(() -> AccountLifecycle.assertHandoverDoneBeforeDisable(null, 2))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未指定接手人")
                .hasMessageContaining("2 件");
    }

    @Test
    void disableRejectedWithPendingApprovals() {
        assertThatThrownBy(() -> AccountLifecycle.assertHandoverDoneBeforeDisable("U9", 1))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不得停用");
    }

    @Test
    void disableAllowedAfterHandover() {
        AccountLifecycle.assertHandoverDoneBeforeDisable("U9", 0);
    }

    @Test
    void enableRequiresVerification() {
        assertThatThrownBy(() -> AccountLifecycle.assertEnableVerified(false))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("重新绑定手机号");
        AccountLifecycle.assertEnableVerified(true);
    }

    @Test
    void longDisabledNeedsReview() {
        LocalDateTime disabledAt = NOW.minusDays(91);

        assertThat(AccountLifecycle.needsReviewBeforeEnable(disabledAt, NOW)).isTrue();
    }

    @Test
    void shortDisabledNoReview() {
        assertThat(AccountLifecycle.needsReviewBeforeEnable(NOW.minusDays(89), NOW)).isFalse();
        assertThat(AccountLifecycle.needsReviewBeforeEnable(null, NOW)).isFalse();
    }

    @Test
    void longDisabledEnableRequiresReviewer() {
        LocalDateTime disabledAt = NOW.minusDays(100);

        assertThatThrownBy(() -> AccountLifecycle.assertReviewProvided(disabledAt, NOW, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("管理员复核");
        AccountLifecycle.assertReviewProvided(disabledAt, NOW, "U0");
    }

    @Test
    void enableMustNotRestoreOldRoles() {
        // 第 593 行禁止项
        assertThatThrownBy(() -> AccountLifecycle.assertNoPermissionRestore(true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不得一键恢复全部旧权限");
    }

    @Test
    void manualLockHasNoAutoUnlock() {
        assertThat(AccountLifecycle.autoUnlockAtFor(
                LoginLockPolicy.LockReason.MANUAL, NOW)).isNull();
        assertThat(AccountLifecycle.autoUnlockAtFor(
                LoginLockPolicy.LockReason.RISK, NOW)).isNull();
        assertThat(AccountLifecycle.autoUnlockAtFor(
                LoginLockPolicy.LockReason.FAIL_COUNT, NOW)).isEqualTo(NOW.plusMinutes(15));
    }

    @Test
    void resetMustNotReturnPlaintext() {
        assertThatThrownBy(() -> AccountLifecycle.assertNoPlaintextPassword("Abc123!@#xyz"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不得返回明文");
    }

    @Test
    void unlockRequiresOperator() {
        assertThatThrownBy(() -> AccountLifecycle.assertManualUnlockOperator(" "))
                .isInstanceOf(BizException.class);
        AccountLifecycle.assertManualUnlockOperator("U0");
    }
}
