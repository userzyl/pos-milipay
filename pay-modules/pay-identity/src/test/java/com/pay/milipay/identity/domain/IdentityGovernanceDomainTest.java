package com.pay.milipay.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.identity.PermissionCodes;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** §3.9 互斥 / 租户自建角色边界 / §3.11.5 密码与找回 / §3.11.2 创建人比较。 */
class IdentityGovernanceDomainTest {

    @Test
    void refundSubmitAndReviewAreMutuallyExclusive() {
        assertThatThrownBy(() -> PermissionExclusivity.assertNoConflict(
                List.of(PermissionCodes.TRADE_REFUND_CREATE, PermissionCodes.TRADE_REFUND_WRITE)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("提交与复核分离");
    }

    @Test
    void costAndRouteAreMutuallyExclusive() {
        assertThat(PermissionExclusivity.conflicts(
                List.of(PermissionCodes.CHANNEL_COST_WRITE, PermissionCodes.ROUTE_RULE_WRITE)))
                .anyMatch(text -> text.contains("成本与路由分离"));
    }

    @Test
    void keyAndOtherAreMutuallyExclusive() {
        assertThatThrownBy(() -> PermissionExclusivity.assertNoConflict(
                List.of(PermissionCodes.MERCHANT_APP_KEY_RESET,
                        PermissionCodes.CHANNEL_CONFIG_WRITE)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("密钥与其他分离");
    }

    @Test
    void nonConflictingCodesPass() {
        PermissionExclusivity.assertNoConflict(
                List.of(PermissionCodes.MCH_TRADE_READ, PermissionCodes.MCH_SETTLEMENT_READ));
        assertThat(PermissionExclusivity.conflicts(List.of())).isEmpty();
    }

    @Test
    void selfServiceRoleRejectsPlatformExclusiveCode() {
        assertThatThrownBy(() -> SelfServiceRolePolicy.assertGrantable(
                List.of(PermissionCodes.CHANNEL_COST_READ),
                List.of(PermissionCodes.CHANNEL_COST_READ)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("平台专属权限");
    }

    @Test
    void selfServiceRoleMustBeAdminSubset() {
        assertThatThrownBy(() -> SelfServiceRolePolicy.assertGrantable(
                List.of(PermissionCodes.MCH_APP_WRITE), List.of(PermissionCodes.MCH_TRADE_READ)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("管理员角色的子集");
        SelfServiceRolePolicy.assertGrantable(
                List.of(PermissionCodes.MCH_TRADE_READ), List.of(PermissionCodes.MCH_TRADE_READ));
    }

    @Test
    void selfServiceRoleRejectsUnknownCode() {
        assertThatThrownBy(() -> SelfServiceRolePolicy.assertGrantable(
                List.of("tenant.custom.code"), List.of("tenant.custom.code")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("白名单");
    }

    @Test
    void builtinRoleIsNotEditableAndCannotBeDeleted() {
        assertThatThrownBy(() -> SelfServiceRolePolicy.assertEditable(true))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(SelfServiceRolePolicy::assertNoPhysicalDelete)
                .isInstanceOf(BizException.class)
                .hasMessageContaining("只能停用");
    }

    @Test
    void roleWithAccountsCannotBeDisabled() {
        assertThatThrownBy(() -> SelfServiceRolePolicy.assertNoAccountsBeforeDisable(3))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("迁移");
        SelfServiceRolePolicy.assertNoAccountsBeforeDisable(0);
    }

    @Test
    void mobileCodecNeverEchoesPlaintext() {
        assertThat(MobileCodec.mask("13800001234")).isEqualTo("138****1234");
        assertThat(MobileCodec.last4("13800001234")).isEqualTo("1234");
        assertThat(MobileCodec.hash("138 0000 1234")).hasSize(64);
        assertThat(MobileCodec.hash("13800001234")).isNotEqualTo("13800001234");
    }

    @Test
    void passwordResetTokenIsOneTimeAndFifteenMinutes() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 13, 10, 0);
        LocalDateTime expire = PasswordResetPolicy.expiryFrom(now);
        assertThat(expire).isEqualTo(now.plusMinutes(15));
        PasswordResetPolicy.assertTokenUsable(expire, null, now.plusMinutes(1));
        assertThatThrownBy(() -> PasswordResetPolicy.assertTokenUsable(expire, null,
                now.plusMinutes(16)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("过期");
        assertThatThrownBy(() -> PasswordResetPolicy.assertTokenUsable(expire, now, now))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("一次性");
    }

    @Test
    void platformRecoveryNeedsSecondAdmin() {
        assertThatThrownBy(() -> PasswordResetPolicy.assertApproval(true, "admin", null))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> PasswordResetPolicy.assertApproval(true, "admin", "admin"))
                .isInstanceOf(BizException.class);
        PasswordResetPolicy.assertApproval(true, "admin", "admin2");
        PasswordResetPolicy.assertApproval(false, "mch", null);
    }

    @Test
    void creatorComparedByAccountObjectNotLoginName() {
        // 创建人账号 U0001 的登录名是 admin；新建登录名也是 admin → 拒绝
        assertThatThrownBy(() -> AccountLifecycle.assertCreatorNotSelf("admin", "admin", "PLATFORM"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("同一人");
        // 登录名不同则允许
        AccountLifecycle.assertCreatorNotSelf("admin", "ops01", "PLATFORM");
        // 非平台岗不适用
        AccountLifecycle.assertCreatorNotSelf("admin", "admin", "MCH");
    }
}
