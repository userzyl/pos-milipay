package com.pay.milipay.govern.domain.branding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import org.junit.jupiter.api.Test;

/** §3.10 B-29 第 567 行：域名四步缺一不可；渠道回调永不用租户域；域名不参与数据归属。 */
class DomainBindingRulesTest {

    @Test
    void callbackOnTenantDomainIsRejected() {
        // 第 567 行：否则租户一换绑，在途订单全部悬空
        assertThatThrownBy(() -> DomainBindingRules.assertCallbackUsesPlatformDomain(
                DomainBindingRules.DomainType.CALLBACK, false))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("永不用租户域");
    }

    @Test
    void callbackOnPlatformDomainPasses() {
        DomainBindingRules.assertCallbackUsesPlatformDomain(
                DomainBindingRules.DomainType.CALLBACK, true);
    }

    @Test
    void subDomainMayBeTenantOwned() {
        // 非 CALLBACK 类型不受"平台主域"约束
        DomainBindingRules.assertCallbackUsesPlatformDomain(
                DomainBindingRules.DomainType.SUB, false);
        DomainBindingRules.assertCallbackUsesPlatformDomain(
                DomainBindingRules.DomainType.CUSTOM, false);
    }

    @Test
    void domainDoesNotDetermineTenant() {
        assertThat(DomainBindingRules.domainDeterminesTenant()).isFalse();
    }

    @Test
    void stepsAreFourInOrder() {
        assertThat(DomainBindingRules.steps()).containsExactly(
                DomainBindingRules.VerifyStep.OWNERSHIP,
                DomainBindingRules.VerifyStep.DNS,
                DomainBindingRules.VerifyStep.CERT,
                DomainBindingRules.VerifyStep.REVIEW);
    }

    @Test
    void nextStepWalksFourSteps() {
        assertThat(DomainBindingRules.nextStep(DomainBindingRules.VerifyStep.NONE))
                .isEqualTo(DomainBindingRules.VerifyStep.OWNERSHIP);
        assertThat(DomainBindingRules.nextStep(DomainBindingRules.VerifyStep.OWNERSHIP))
                .isEqualTo(DomainBindingRules.VerifyStep.DNS);
        assertThat(DomainBindingRules.nextStep(DomainBindingRules.VerifyStep.DNS))
                .isEqualTo(DomainBindingRules.VerifyStep.CERT);
        assertThat(DomainBindingRules.nextStep(DomainBindingRules.VerifyStep.CERT))
                .isEqualTo(DomainBindingRules.VerifyStep.REVIEW);
        assertThat(DomainBindingRules.nextStep(DomainBindingRules.VerifyStep.REVIEW)).isNull();
    }

    @Test
    void fullyVerifiedOnlyAtReview() {
        assertThat(DomainBindingRules.fullyVerified(DomainBindingRules.VerifyStep.CERT)).isFalse();
        assertThat(DomainBindingRules.fullyVerified(DomainBindingRules.VerifyStep.REVIEW)).isTrue();
    }

    @Test
    void skippingCertStepRejected() {
        assertThatThrownBy(() -> DomainBindingRules.assertStepInOrder(
                DomainBindingRules.VerifyStep.DNS, DomainBindingRules.VerifyStep.REVIEW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("顺序");
    }

    @Test
    void inOrderStepPasses() {
        DomainBindingRules.assertStepInOrder(DomainBindingRules.VerifyStep.OWNERSHIP,
                DomainBindingRules.VerifyStep.DNS);
    }

    @Test
    void advancingAfterCompletionRejected() {
        assertThatThrownBy(() -> DomainBindingRules.assertStepInOrder(
                DomainBindingRules.VerifyStep.REVIEW, DomainBindingRules.VerifyStep.REVIEW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已完成四步");
    }

    @Test
    void customDomainUnusableUntilFourStepsDone() {
        assertThatThrownBy(() -> DomainBindingRules.assertUsable(
                DomainBindingRules.VerifyStep.CERT, "CUSTOM"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("四步校验未全部完成");
    }

    @Test
    void customDomainUsableAfterReview() {
        DomainBindingRules.assertUsable(DomainBindingRules.VerifyStep.REVIEW, "CUSTOM");
    }

    @Test
    void subDomainUsableWithoutFourSteps() {
        // 子域由平台签发，无需归属证明四步
        DomainBindingRules.assertUsable(DomainBindingRules.VerifyStep.NONE, "SUB");
    }

    @Test
    void domainFormatRejectsSchemeAndPort() {
        assertThatThrownBy(() -> DomainBindingRules.assertDomainFormat("https://pay.example.com"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> DomainBindingRules.assertDomainFormat("pay.example.com:8443"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> DomainBindingRules.assertDomainFormat("*.example.com"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void domainFormatRejectsEmpty() {
        assertThatThrownBy(() -> DomainBindingRules.assertDomainFormat(" "))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> DomainBindingRules.assertDomainFormat(null))
                .isInstanceOf(BizException.class);
    }

    @Test
    void domainFormatAcceptsNormalHost() {
        DomainBindingRules.assertDomainFormat("pay.example.com");
        DomainBindingRules.assertDomainFormat("m-1.sp-example.co");
    }
}
