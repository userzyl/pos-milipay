package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.merchant.repository.ProfitRuleRepository;
import com.pay.milipay.merchant.repository.RateVersionRepository;
import com.pay.milipay.merchant.repository.model.ProfitRulePO;
import com.pay.milipay.merchant.repository.model.RateVersionPO;
import com.pay.milipay.merchant.service.impl.RateAdminServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** §5.7 / B-06 / AUD-14：调价五步、版本链、并存拒绝、回滚与批量整单拒绝。 */
class RateAdminServiceTest {

    private RateVersionRepository rateRepository;
    private ProfitRuleRepository profitRuleRepository;
    private RateAdminService service;

    @BeforeEach
    void setUp() {
        rateRepository = mock(RateVersionRepository.class);
        profitRuleRepository = mock(ProfitRuleRepository.class);
        service = serverBoundService();
        when(rateRepository.insert(any())).thenReturn(1);
        when(rateRepository.updateById(any())).thenReturn(1);
        when(rateRepository.selectList(any())).thenReturn(List.of());
    }

    /** F06：save/approve/effect 需要的服务端数据来源。 */
    @SuppressWarnings("unchecked")
    private RateAdminService serverBoundService() {
        com.pay.milipay.merchant.repository.MchProfileRepository mchRepo =
                mock(com.pay.milipay.merchant.repository.MchProfileRepository.class);
        com.pay.milipay.merchant.repository.model.MchProfilePO mch =
                new com.pay.milipay.merchant.repository.model.MchProfilePO();
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.spNo = "SP1";
        when(mchRepo.selectOne(any())).thenReturn(mch);

        com.pay.milipay.merchant.repository.SpContractRepository contractRepo =
                mock(com.pay.milipay.merchant.repository.SpContractRepository.class);
        com.pay.milipay.merchant.repository.model.SpContractPO contract =
                new com.pay.milipay.merchant.repository.model.SpContractPO();
        contract.maxRateBp = 60;
        when(contractRepo.selectOne(any())).thenReturn(contract);

        com.pay.milipay.contracts.channel.ChannelQueryApi channel =
                mock(com.pay.milipay.contracts.channel.ChannelQueryApi.class);
        when(channel.lowestCostBp("SP1")).thenReturn(java.util.OptionalInt.of(15));
        // F06 fail-closed：商户有可用号源分配时按台账最低成本核定下限（此处与服务商成本一致）。
        when(channel.lowestCostBpForMerchant("M1", "SP1")).thenReturn(java.util.OptionalInt.of(15));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.channel.ChannelQueryApi>
                channelProvider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(channelProvider.getIfAvailable()).thenReturn(channel);

        com.pay.milipay.contracts.config.PlatformConfigApi config =
                mock(com.pay.milipay.contracts.config.PlatformConfigApi.class);
        when(config.valueAsLong("rate.platform_retain_bp", "SP1"))
                .thenReturn(java.util.OptionalLong.of(5));
        when(config.valueAsLong("rate.self_adjust_step_bp", "SP1"))
                .thenReturn(java.util.OptionalLong.of(5));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.config.PlatformConfigApi>
                configProvider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(configProvider.getIfAvailable()).thenReturn(config);

        return new RateAdminServiceImpl(rateRepository, profitRuleRepository, mchRepo,
                contractRepo, channelProvider, configProvider);
    }

    @Test
    void trialDoesNotPersistAndReportsViolation() {
        RateAdminService.TrialResult result = service.trial(new RateAdminService.TrialCommand(
                "T1", "M1", 10, 20, 0, 0, null));

        assertThat(result.ok()).isFalse();
        assertThat(result.violationCode()).isEqualTo("BELOW_COST");
        // 试算不落库：没有任何 insert
        org.mockito.Mockito.verify(rateRepository, org.mockito.Mockito.never()).insert(any());
    }

    @Test
    void saveCreatesDraftWithNextVersion() {
        RateAdminService.RateView view = service.save(new RateAdminService.SaveCommand(
                "T1", "M1", 38, 0L, null, LocalDateTime.now().plusDays(1), "DOC1", "u1", "op1"));

        assertThat(view.status()).isEqualTo("DRAFT");
        assertThat(view.versionNo()).isEqualTo("RV0001");
        assertThat(view.rateBp()).isEqualTo(38);
    }

    @Test
    void saveRejectsWhenPendingVersionExists() {
        RateVersionPO pending = new RateVersionPO();
        pending.tenantId = "T1";
        pending.mchNo = "M1";
        pending.versionNo = "RV0002";
        pending.status = "PENDING";
        pending.effectiveFrom = LocalDateTime.now().plusDays(1);
        when(rateRepository.selectList(any())).thenReturn(List.of(pending));

        assertThatThrownBy(() -> service.save(new RateAdminService.SaveCommand(
                "T1", "M1", 40, 0L, null, null, "DOC1", "u1", "op1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("待生效版本");
    }

    @Test
    void effectRequiresConfirmDoc() {
        RateVersionPO pending = new RateVersionPO();
        pending.tenantId = "T1";
        pending.mchNo = "M1";
        pending.versionNo = "RV0002";
        pending.status = "PENDING";
        when(rateRepository.selectOne(any())).thenReturn(pending);

        assertThatThrownBy(() -> service.effect("T1", "M1", "RV0002", LocalDateTime.now()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("费率确认书");
    }

    @Test
    void effectExpiresOtherEffectiveVersions() {
        RateVersionPO pending = new RateVersionPO();
        pending.tenantId = "T1";
        pending.mchNo = "M1";
        pending.versionNo = "RV0002";
        pending.status = "PENDING";
        pending.confirmDocRef = "DOC1";
        pending.rateBp = 40;
        pending.costBpSnapshot = 15;
        pending.spProfitBpSnapshot = 20;
        pending.platformRetainBpSnapshot = 5;
        pending.effectiveFrom = LocalDateTime.now().minusMinutes(1);
        RateVersionPO oldEffective = new RateVersionPO();
        oldEffective.tenantId = "T1";
        oldEffective.mchNo = "M1";
        oldEffective.versionNo = "RV0001";
        oldEffective.status = "EFFECTIVE";
        when(rateRepository.selectOne(any())).thenReturn(pending);
        when(rateRepository.selectList(any())).thenReturn(List.of(oldEffective));

        RateAdminService.RateView view = service.effect("T1", "M1", "RV0002", LocalDateTime.now());

        assertThat(view.status()).isEqualTo("EFFECTIVE");
        assertThat(oldEffective.status).isEqualTo("EXPIRED");
    }

    @Test
    void rollbackCreatesNewVersionInsteadOfDeleting() {
        RateVersionPO target = new RateVersionPO();
        target.tenantId = "T1";
        target.mchNo = "M1";
        target.versionNo = "RV0001";
        target.rateBp = 30;
        target.fixedFee = 0L;
        target.confirmDocRef = "DOC1";
        target.status = "EXPIRED";
        when(rateRepository.selectOne(any())).thenReturn(target);

        RateAdminService.RateView view = service.rollback("T1", "M1", "RV0001", "op1", "改错了");

        assertThat(view.rateBp()).isEqualTo(30);
        assertThat(view.versionNo()).isEqualTo("RV0001"); // 无历史时从 0001 起算
        org.mockito.Mockito.verify(rateRepository, org.mockito.Mockito.atLeastOnce()).insert(any());
        org.mockito.Mockito.verify(rateRepository, org.mockito.Mockito.never()).deleteById(any());
    }

    @Test
    void batchRejectsWholeOrderWhenOneItemInvalid() {
        RateAdminService.SaveCommand good = new RateAdminService.SaveCommand(
                "T1", "M1", 38, 0L, null, null, "DOC1", "u1", "op1");
        RateAdminService.SaveCommand bad = new RateAdminService.SaveCommand(
                "T1", null, 38, 0L, null, null, "DOC1", "u1", "op1");

        assertThatThrownBy(() -> service.batch(new RateAdminService.BatchCommand(
                List.of(good, bad), "批量", "OP1")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void selfAdjustRejectsOutOfRangeWithoutTruncation() {
        assertThatThrownBy(() -> service.selfAdjust("SP1", "T1", "M1", 10, "sp"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("最低可设费率");
    }

    @Test
    void selfAdjustInRangeCreatesDraft() {
        RateAdminService.RateView view = service.selfAdjust("SP1", "T1", "M1", 25, "sp");
        assertThat(view.rateBp()).isEqualTo(25);
        assertThat(view.status()).isEqualTo("DRAFT");
    }

    /** F06 fail-closed：下限按商户台账分配的最低成本核定，不是服务商全量最低价。 */
    @Test
    void selfAdjustFloorUsesMerchantAllocationLowestCost() {
        // 台账分配最低成本 20bp（高于服务商全量最低 15bp）→ 下限 = 20 + 5 = 25bp。
        // 若误回退服务商成本（下限 20bp），22bp 会被放行；按台账口径 22bp 必须拒绝。
        com.pay.milipay.merchant.repository.MchProfileRepository mchRepo =
                mock(com.pay.milipay.merchant.repository.MchProfileRepository.class);
        com.pay.milipay.merchant.repository.model.MchProfilePO mch =
                new com.pay.milipay.merchant.repository.model.MchProfilePO();
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.spNo = "SP1";
        when(mchRepo.selectOne(any())).thenReturn(mch);
        com.pay.milipay.merchant.repository.SpContractRepository contractRepo =
                mock(com.pay.milipay.merchant.repository.SpContractRepository.class);
        com.pay.milipay.merchant.repository.model.SpContractPO contract =
                new com.pay.milipay.merchant.repository.model.SpContractPO();
        contract.maxRateBp = 60;
        when(contractRepo.selectOne(any())).thenReturn(contract);
        com.pay.milipay.contracts.channel.ChannelQueryApi channel =
                mock(com.pay.milipay.contracts.channel.ChannelQueryApi.class);
        when(channel.lowestCostBp("SP1")).thenReturn(java.util.OptionalInt.of(15));
        when(channel.lowestCostBpForMerchant("M1", "SP1")).thenReturn(java.util.OptionalInt.of(20));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.channel.ChannelQueryApi>
                channelProvider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(channelProvider.getIfAvailable()).thenReturn(channel);
        com.pay.milipay.contracts.config.PlatformConfigApi config =
                mock(com.pay.milipay.contracts.config.PlatformConfigApi.class);
        when(config.valueAsLong(any(), any())).thenReturn(java.util.OptionalLong.of(5));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.config.PlatformConfigApi>
                configProvider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(configProvider.getIfAvailable()).thenReturn(config);
        RateAdminService bound = new RateAdminServiceImpl(rateRepository, profitRuleRepository,
                mchRepo, contractRepo, channelProvider, configProvider);

        assertThatThrownBy(() -> bound.selfAdjust("SP1", "T1", "M1", 22, "sp"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("最低可设费率");
        // 25bp 恰好等于台账口径下限（20+5）→ 放行并生成 DRAFT
        RateAdminService.RateView view = bound.selfAdjust("SP1", "T1", "M1", 25, "sp");
        assertThat(view.status()).isEqualTo("DRAFT");
    }

    /** F06 fail-closed：无分配/未实现 → 直接拒绝，不回退服务商最低成本。 */
    @Test
    void selfAdjustRejectsWhenMerchantHasNoAllocation() {
        com.pay.milipay.merchant.repository.MchProfileRepository mchRepo =
                mock(com.pay.milipay.merchant.repository.MchProfileRepository.class);
        com.pay.milipay.merchant.repository.model.MchProfilePO mch =
                new com.pay.milipay.merchant.repository.model.MchProfilePO();
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.spNo = "SP1";
        when(mchRepo.selectOne(any())).thenReturn(mch);
        com.pay.milipay.merchant.repository.SpContractRepository contractRepo =
                mock(com.pay.milipay.merchant.repository.SpContractRepository.class);
        com.pay.milipay.merchant.repository.model.SpContractPO contract =
                new com.pay.milipay.merchant.repository.model.SpContractPO();
        contract.maxRateBp = 60;
        when(contractRepo.selectOne(any())).thenReturn(contract);
        // lowestCostBpForMerchant 未 stub → 默认 empty；即便服务商有成本(15)也必须拒绝。
        com.pay.milipay.contracts.channel.ChannelQueryApi channel =
                mock(com.pay.milipay.contracts.channel.ChannelQueryApi.class);
        when(channel.lowestCostBp("SP1")).thenReturn(java.util.OptionalInt.of(15));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.channel.ChannelQueryApi>
                channelProvider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(channelProvider.getIfAvailable()).thenReturn(channel);
        com.pay.milipay.contracts.config.PlatformConfigApi config =
                mock(com.pay.milipay.contracts.config.PlatformConfigApi.class);
        when(config.valueAsLong(any(), any())).thenReturn(java.util.OptionalLong.of(5));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.config.PlatformConfigApi>
                configProvider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(configProvider.getIfAvailable()).thenReturn(config);
        RateAdminService bound = new RateAdminServiceImpl(rateRepository, profitRuleRepository,
                mchRepo, contractRepo, channelProvider, configProvider);

        assertThatThrownBy(() -> bound.selfAdjust("SP1", "T1", "M1", 25, "sp"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无可用号源成本数据")
                .extracting(e -> ((BizException) e).errorCode().code())
                .isEqualTo("10100005"); // PARAM_INVALID
        org.mockito.Mockito.verify(rateRepository, org.mockito.Mockito.never()).insert(any());
    }

    @Test
    void saveRejectsBelowCost() {
        assertThatThrownBy(() -> service.save(new RateAdminService.SaveCommand(
                "T1", "M1", 10, 0L, null, null, "DOC1", "u1", "op1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不能为负");
    }

    @Test
    void effectBeforeEffectiveFromStaysPendingAndRejects() {
        RateVersionPO pending = new RateVersionPO();
        pending.tenantId = "T1";
        pending.mchNo = "M1";
        pending.versionNo = "RV0002";
        pending.status = "PENDING";
        pending.confirmDocRef = "DOC1";
        pending.rateBp = 40;
        pending.costBpSnapshot = 15;
        pending.spProfitBpSnapshot = 20;
        pending.platformRetainBpSnapshot = 5;
        pending.effectiveFrom = LocalDateTime.now().plusDays(1);
        when(rateRepository.selectOne(any())).thenReturn(pending);

        assertThatThrownBy(() -> service.effect("T1", "M1", "RV0002", LocalDateTime.now()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未到生效时间");
        assertThat(pending.status).isEqualTo("PENDING");
    }

    @Test
    void profitRuleRejectsFourthLevel() {
        assertThatThrownBy(() -> service.saveProfitRule("SP1", "SP001", 4, "GROSS", 10, null,
                null, "op"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("1–3 级");
    }

    @Test
    void profitRuleRejectsInvertedChain() {
        ProfitRulePO level1 = new ProfitRulePO();
        level1.level = 1;
        level1.rateBp = 15;
        level1.status = "EFFECTIVE";
        when(profitRuleRepository.selectList(any())).thenReturn(List.of(level1));

        // 验收要点 3：给二级配 0.20% 高于服务商 0.15%
        assertThatThrownBy(() -> service.saveProfitRule("SP1", "SP001", 2, "GROSS", 20, null,
                null, "op"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不得高于上级");
    }

    @Test
    void profitRuleAllowsEqualRate() {
        ProfitRulePO level1 = new ProfitRulePO();
        level1.level = 1;
        level1.rateBp = 15;
        level1.status = "EFFECTIVE";
        when(profitRuleRepository.selectList(any())).thenReturn(List.of(level1));

        // §5.7.4：相等允许
        RateAdminService.ProfitRuleView view =
                service.saveProfitRule("SP1", "SP001", 2, "GROSS", 15, null, null, "op");
        assertThat(view.rateBp()).isEqualTo(15);
    }
}
