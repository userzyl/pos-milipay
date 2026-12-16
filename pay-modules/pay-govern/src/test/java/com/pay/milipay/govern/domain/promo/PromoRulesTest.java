package com.pay.milipay.govern.domain.promo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * §14.6 B-30 营销红线。
 *
 * <p>重点是六条红线各自的拒绝路径，尤其是 G1（不得出现平台内可消费余额）
 * 与"积分不可兑现金"——这两条一旦放过，产品性质就变了。</p>
 */
class PromoRulesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Test
    void stackRuleMustBeExplicit() {
        assertThatThrownBy(() -> PromoRules.assertStackRuleDeclared(null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("必须明确声明");
    }

    @Test
    void stackableRequiresGroup() {
        assertThatThrownBy(() -> PromoRules.assertStackRuleDeclared(
                PromoRules.StackRule.STACKABLE, " "))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("叠加组");
    }

    @Test
    void stackableWithGroupPasses() {
        PromoRules.assertStackRuleDeclared(PromoRules.StackRule.STACKABLE, "G1");
        PromoRules.assertStackRuleDeclared(PromoRules.StackRule.EXCLUSIVE, null);
    }

    @Test
    void exclusiveCannotStackWithAnything() {
        assertThat(PromoRules.canStack(PromoRules.StackRule.EXCLUSIVE, "G1",
                PromoRules.StackRule.STACKABLE, "G1")).isFalse();
        assertThat(PromoRules.canStack(PromoRules.StackRule.STACKABLE, "G1",
                PromoRules.StackRule.EXCLUSIVE, "G2")).isFalse();
    }

    @Test
    void sameGroupStacks() {
        assertThat(PromoRules.canStack(PromoRules.StackRule.STACKABLE, "G1",
                PromoRules.StackRule.STACKABLE, "G1")).isTrue();
    }

    @Test
    void differentGroupsDoNotStack() {
        assertThat(PromoRules.canStack(PromoRules.StackRule.STACKABLE, "G1",
                PromoRules.StackRule.STACKABLE, "G2")).isFalse();
    }

    @Test
    void prorataRefundByShare() {
        // 券 1000 分，付 10000 分，退 2500 分 → 退券 250 分
        assertThat(PromoRules.prorataRefund(1000, 2500, 10000)).isEqualTo(250);
    }

    @Test
    void prorataFullRefundReturnsWholeGrant() {
        assertThat(PromoRules.prorataRefund(1000, 10000, 10000)).isEqualTo(1000);
        assertThat(PromoRules.prorataRefund(1000, 12000, 10000)).isEqualTo(1000);
    }

    @Test
    void prorataRoundsDown() {
        // 1000 * 1 / 3 = 333.33 → 333（宁少退不多退）
        assertThat(PromoRules.prorataRefund(1000, 1, 3)).isEqualTo(333);
    }

    @Test
    void prorataZeroOnInvalidInput() {
        assertThat(PromoRules.prorataRefund(0, 100, 1000)).isZero();
        assertThat(PromoRules.prorataRefund(1000, 0, 1000)).isZero();
        assertThat(PromoRules.prorataRefund(1000, 100, 0)).isZero();
    }

    @Test
    void expiredCouponCannotBeCompensated() {
        assertThatThrownBy(() -> PromoRules.assertNotCompensateExpired(true, true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("过期不退");
    }

    @Test
    void unexpiredOrNoCompensationPasses() {
        PromoRules.assertNotCompensateExpired(true, false);
        PromoRules.assertNotCompensateExpired(false, true);
    }

    @Test
    void expiryBoundary() {
        LocalDateTime validTo = NOW.minusSeconds(1);
        assertThat(PromoRules.expired(validTo, NOW)).isTrue();
        assertThat(PromoRules.expired(NOW.plusSeconds(1), NOW)).isFalse();
        assertThat(PromoRules.expired(null, NOW)).isFalse();
    }

    @Test
    void pointsCannotBeCashedOut() {
        // 第 3203 行：积分不计入资金、不可兑现金
        assertThatThrownBy(() -> PromoRules.assertPointsNotCashable(true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可兑现金");
        PromoRules.assertPointsNotCashable(false);
    }

    @Test
    void pointsComputedAsIntegers() {
        assertThat(PromoRules.pointsFor(10000, 1)).isEqualTo(10000);
        assertThat(PromoRules.pointsFor(0, 1)).isZero();
        assertThat(PromoRules.pointsFor(10000, 0)).isZero();
        assertThat(PromoRules.pointsFor(-1, 1)).isZero();
    }

    @Test
    void storedValueRequiresSeparation() {
        assertThatThrownBy(() -> PromoRules.assertStoredValueCompliant(
                false, false, false, "FL001"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("分离记账");
    }

    @Test
    void storedValueBonusNotWithdrawable() {
        assertThatThrownBy(() -> PromoRules.assertStoredValueCompliant(
                true, true, false, "FL001"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可提现");
    }

    @Test
    void storedValueBonusNotTransferable() {
        assertThatThrownBy(() -> PromoRules.assertStoredValueCompliant(
                true, false, true, "FL001"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可转赠");
    }

    @Test
    void storedValueRequiresFiling() {
        assertThatThrownBy(() -> PromoRules.assertStoredValueCompliant(
                true, false, false, ""))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("需备案");
    }

    @Test
    void storedValueCompliantPasses() {
        PromoRules.assertStoredValueCompliant(true, false, false, "FL-2026-001");
    }

    @Test
    void consumableBalanceIsG1Violation() {
        // 第 3203 行最后一句：一旦出现"平台内可消费余额"即触碰 G1
        assertThatThrownBy(() -> PromoRules.assertNoConsumableBalance("createBalance"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("G1");
        assertThatThrownBy(() -> PromoRules.assertNoConsumableBalance("withdraw"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> PromoRules.assertNoConsumableBalance("用户余额入账"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> PromoRules.assertNoConsumableBalance("储值提现"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void nonBalanceOperationsPass() {
        PromoRules.assertNoConsumableBalance("issueCoupon");
        PromoRules.assertNoConsumableBalance(null);
    }

    @Test
    void couponRequiresDiscount() {
        assertThatThrownBy(() -> PromoRules.assertFieldsMatchType(
                PromoRules.CampaignType.COUPON, null, null, null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("discount_fen");
    }

    @Test
    void couponRejectsPointsField() {
        assertThatThrownBy(() -> PromoRules.assertFieldsMatchType(
                PromoRules.CampaignType.COUPON, null, 500L, null, 1))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("积分字段");
    }

    @Test
    void discountRequiresThreshold() {
        assertThatThrownBy(() -> PromoRules.assertFieldsMatchType(
                PromoRules.CampaignType.DISCOUNT, null, 500L, null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("门槛");
    }

    @Test
    void discountPassesWithBothFields() {
        PromoRules.assertFieldsMatchType(
                PromoRules.CampaignType.DISCOUNT, 10000L, 500L, null, null);
    }

    @Test
    void pointsRejectsDiscountField() {
        assertThatThrownBy(() -> PromoRules.assertFieldsMatchType(
                PromoRules.CampaignType.POINTS, null, 500L, null, 1))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可兑现金");
    }

    @Test
    void pointsRequiresRate() {
        assertThatThrownBy(() -> PromoRules.assertFieldsMatchType(
                PromoRules.CampaignType.POINTS, null, null, null, 0))
                .isInstanceOf(BizException.class);
        PromoRules.assertFieldsMatchType(
                PromoRules.CampaignType.POINTS, null, null, null, 1);
    }

    @Test
    void storedRuleRejectsCouponFields() {
        assertThatThrownBy(() -> PromoRules.assertFieldsMatchType(
                PromoRules.CampaignType.STORED_RULE, 1000L, null, null, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不存余额");
        PromoRules.assertFieldsMatchType(
                PromoRules.CampaignType.STORED_RULE, null, null, null, null);
    }

    @Test
    void validWindowChecked() {
        assertThatThrownBy(() -> PromoRules.assertValidWindow(null, NOW))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> PromoRules.assertValidWindow(NOW, NOW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("晚于");
        PromoRules.assertValidWindow(NOW, NOW.plusDays(1));
    }

    @Test
    void stackingListRejectedWhenExclusivePresent() {
        assertThatThrownBy(() -> PromoRules.assertStackable(
                List.of(PromoRules.StackRule.STACKABLE, PromoRules.StackRule.EXCLUSIVE),
                List.of("G1", "G1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可同时使用");
    }

    @Test
    void stackingListPassesWhenAllStackableInSameGroup() {
        PromoRules.assertStackable(
                List.of(PromoRules.StackRule.STACKABLE, PromoRules.StackRule.STACKABLE),
                List.of("G1", "G1"));
    }
}
