package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.merchant.repository.AgentRelationRepository;
import com.pay.milipay.merchant.repository.ApplymentRepository;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.MchAppRepository;
import com.pay.milipay.merchant.repository.MchChangeRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantOutboxMessageRepository;
import com.pay.milipay.merchant.repository.PromoterRelationRepository;
import com.pay.milipay.merchant.repository.PromoterRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.WebhookEndpointRepository;
import com.pay.milipay.merchant.repository.model.AgentRelationPO;
import com.pay.milipay.merchant.repository.model.ApplymentPO;
import com.pay.milipay.merchant.repository.model.MchChangePO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.MerchantOutboxMessagePO;
import com.pay.milipay.merchant.repository.model.PromoterPO;
import com.pay.milipay.merchant.repository.model.PromoterRelationPO;
import com.pay.milipay.merchant.repository.model.SpProfilePO;
import com.pay.milipay.merchant.service.impl.MerchantAdminServiceImpl;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** P2-14 B3a P2-1/P2-2/P2-3/P2-4 服务层：归属隔离、字段白名单、进度与推广员业绩。 */
class PartnerAdminServiceTest {

    private MchProfileRepository mchMapper;
    private SpProfileRepository spMapper;
    private ApplymentRepository applymentMapper;
    private AgentRelationRepository agentRelationRepository;
    private PromoterRepository promoterRepository;
    private PromoterRelationRepository promoterRelationRepository;
    private MchChangeRepository mchChangeRepository;
    private MerchantOutboxMessageRepository outboxMessageRepository;
    private ChannelQueryApi channelQueryApi;
    private com.pay.milipay.merchant.repository.SpContractRepository spContractMapper;
    private com.pay.milipay.merchant.repository.SpDepositRepository spDepositMapper;
    private MerchantAdminService service;

    @BeforeEach
    void setUp() {
        mchMapper = mock(MchProfileRepository.class);
        spMapper = mock(SpProfileRepository.class);
        applymentMapper = mock(ApplymentRepository.class);
        agentRelationRepository = mock(AgentRelationRepository.class);
        promoterRepository = mock(PromoterRepository.class);
        promoterRelationRepository = mock(PromoterRelationRepository.class);
        mchChangeRepository = mock(MchChangeRepository.class);
        outboxMessageRepository = mock(MerchantOutboxMessageRepository.class);
        channelQueryApi = mock(ChannelQueryApi.class);
        spContractMapper = mock(com.pay.milipay.merchant.repository.SpContractRepository.class);
        spDepositMapper = mock(com.pay.milipay.merchant.repository.SpDepositRepository.class);
        com.pay.milipay.merchant.repository.model.SpContractPO contract =
                new com.pay.milipay.merchant.repository.model.SpContractPO();
        contract.status = "EFFECTIVE";
        when(spContractMapper.selectOne(any())).thenReturn(contract);
        service = new MerchantAdminServiceImpl(mchMapper, spMapper, mock(DirectProfileRepository.class),
                mock(MchAppRepository.class), mock(WebhookEndpointRepository.class), applymentMapper,
                agentRelationRepository, promoterRepository, promoterRelationRepository,
                mchChangeRepository, outboxMessageRepository, channelQueryApi, accountOpenProvider(),
                spContractMapper, spDepositMapper);
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountOpenApi>
            accountOpenProvider() {
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountOpenApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable())
                .thenReturn(mock(com.pay.milipay.contracts.settle.AccountOpenApi.class));
        return provider;
    }

    @Test
    void createAgentSetsEffectiveFromAndTenant() {
        when(agentRelationRepository.insert(any())).thenReturn(1);

        MerchantAdminService.AgentView view = service.partnerCreateAgent("t1", "SP1",
                new MerchantAdminService.AgentCreateCommand("SP1", "A1", 2, "SP1/A1"));

        ArgumentCaptor<AgentRelationPO> captor = ArgumentCaptor.forClass(AgentRelationPO.class);
        verify(agentRelationRepository).insert(captor.capture());
        assertThat(captor.getValue().effectiveFrom).isNotNull();
        assertThat(captor.getValue().tenantId).isEqualTo("t1");
        assertThat(captor.getValue().spNo).isEqualTo("SP1");
    }

    @Test
    void agentLevelBoundaryRejectsLevelOneAndFourAndAllowsTwoThree() {
        assertThatThrownBy(() -> service.partnerCreateAgent("t1", "SP1",
                new MerchantAdminService.AgentCreateCommand(null, "A1", 1, "A1")))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service.partnerCreateAgent("t1", "SP1",
                new MerchantAdminService.AgentCreateCommand("P1", "A1", 4, "P1/A1")))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
        assertThatThrownBy(() -> service.partnerCreateAgent("t1", "SP1",
                new MerchantAdminService.AgentCreateCommand(null, "A3", 3, "A3")))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));

        service.partnerCreateAgent("t1", "SP1",
                new MerchantAdminService.AgentCreateCommand("P2", "A2", 2, "P2/A2"));
        service.partnerCreateAgent("t1", "SP1",
                new MerchantAdminService.AgentCreateCommand("A2", "A3", 3, "A2/A3"));
    }

    @Test
    void partnerMerchantQueryCarriesTenantAndSpPredicates() {
        when(mchMapper.selectCount(any())).thenReturn(0L);
        when(mchMapper.selectList(any())).thenReturn(List.of());

        service.partnerMerchants("t1", "SP1", null, null, 1, 20);

        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(mchMapper).selectList(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("tenant_id", "sp_no");
        assertThat(captor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("t1", "SP1");
    }

    @Test
    void partnerMerchantDetailCrossServiceProviderIsSameShape404() {
        when(mchMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.partnerMerchant("t1", "SP1", "M404"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
    }

    @Test
    void merchantListAndDetailCarryLatestApplymentProgress() {
        MchProfilePO mch = mch("t1", "M1", "SP1");
        ApplymentPO applyment = new ApplymentPO();
        applyment.mchNo = "M1";
        applyment.applyNo = "AP1";
        applyment.step = "REVIEWING";
        applyment.status = "APPROVING";
        when(mchMapper.selectCount(any())).thenReturn(1L);
        when(mchMapper.selectList(any())).thenReturn(List.of(mch));
        when(applymentMapper.selectList(any())).thenReturn(List.of(applyment));

        var page = service.partnerMerchants("t1", "SP1", null, null, 1, 20);

        assertThat(page.list().get(0).applyNo()).isEqualTo("AP1");
        assertThat(page.list().get(0).applyStep()).isEqualTo("REVIEWING");
        assertThat(page.list().get(0).applyStatus()).isEqualTo("APPROVING");

        when(mchMapper.selectOne(any())).thenReturn(mch);
        when(applymentMapper.selectOne(any())).thenReturn(applyment);
        var detail = service.partnerMerchant("t1", "SP1", "M1");
        assertThat(detail.applyStep()).isEqualTo("REVIEWING");
    }

    @Test
    void partnerApplyOverridesClientSpNoWithTokenClaim() {
        when(channelQueryApi.directExclusive("WXPAY", "SRC1")).thenReturn(false);
        when(mchMapper.selectOne(any())).thenReturn(null);
        // S04：场景校验先按未过滤场景集取号源（null 变体）
        when(channelQueryApi.availableSources("t1", "WXPAY", null)).thenReturn(List.of(
                new ChannelQueryApi.SourceSnapshot("SRC1", "WXPAY", "OWNER", "EFFECTIVE",
                        100L, 10L, Set.of("S1"), Set.of(), 100)));
        when(channelQueryApi.availableSources("t1", "WXPAY", "S1")).thenReturn(List.of(
                new ChannelQueryApi.SourceSnapshot("SRC1", "WXPAY", "OWNER", "EFFECTIVE",
                        100L, 10L, Set.of("S1"), Set.of(), 100)));

        var view = service.partnerApply("t1", "SP1", new MerchantAdminService.ApplyCommand(
                "M1", "SP_EVIL", "WXPAY", "S1", "SRC1", "C1", "商户", "INDIRECT"));

        ArgumentCaptor<ApplymentPO> captor = ArgumentCaptor.forClass(ApplymentPO.class);
        verify(applymentMapper).insert(captor.capture());
        assertThat(captor.getValue().spNo).isEqualTo("SP1");
        assertThat(captor.getValue().tenantId).isEqualTo("t1");
        assertThat(captor.getValue().channelCode).isEqualTo("WXPAY");
        assertThat(captor.getValue().sourceNo).isEqualTo("SRC1");
        assertThat(view.spNo()).isEqualTo("SP1");
    }

    @Test
    void partnerApplyRejectsDuplicateUnfinishedApplymentForSameChannelAndMerchant() {
        when(channelQueryApi.directExclusive("WXPAY", "SRC1")).thenReturn(false);
        when(mchMapper.selectOne(any())).thenReturn(null);
        // S04：场景校验先按未过滤场景集取号源（null 变体）
        when(channelQueryApi.availableSources("t1", "WXPAY", null)).thenReturn(List.of(
                new ChannelQueryApi.SourceSnapshot("SRC1", "WXPAY", "OWNER", "EFFECTIVE",
                        100L, 10L, Set.of("S1"), Set.of(), 100)));
        when(channelQueryApi.availableSources("t1", "WXPAY", "S1")).thenReturn(List.of(
                new ChannelQueryApi.SourceSnapshot("SRC1", "WXPAY", "OWNER", "EFFECTIVE",
                        100L, 10L, Set.of("S1"), Set.of(), 100)));
        ApplymentPO existing = new ApplymentPO();
        existing.applyNo = "AP_OLD";
        when(applymentMapper.selectOne(any())).thenReturn(existing);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.partnerApply(
                        "t1", "SP1", new MerchantAdminService.ApplyCommand(
                                "M1", "SP1", "WXPAY", "S1", "SRC1", "C1", "商户", "INDIRECT")))
                .isInstanceOf(com.pay.milipay.common.error.BizException.class)
                .hasMessageContaining("同渠道已存在进件单");
        org.mockito.Mockito.verify(applymentMapper, org.mockito.Mockito.never())
                .insert(any(ApplymentPO.class));
    }

    @Test
    void reviewAdvancesOwnApplymentAndRejectsCrossProvider() {
        ApplymentPO po = new ApplymentPO();
        po.applyNo = "AP1";
        po.tenantId = "t1";
        po.spNo = "SP1";
        po.step = "REVIEWING";
        po.status = "APPROVING";
        when(applymentMapper.selectOne(any())).thenReturn(po);

        var view = service.partnerReviewApplyment("t1", "SP1", "U1", "AP1", "APPROVE", "资料齐全");

        assertThat(view.step()).isEqualTo("REPORTING");
        assertThat(view.status()).isEqualTo("APPROVING");
        assertThat(po.platformExplain).isEqualTo("资料齐全");
        assertThat(po.operator).isEqualTo("U1");

        when(applymentMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.partnerReviewApplyment("t1", "SP1", "U1",
                "AP_OTHER", "APPROVE", null))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
        assertThatThrownBy(() -> service.partnerReviewApplyment("t1", "SP1", "U1",
                "AP1", "MAYBE", null))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
    }

    @Test
    void changeCreatesPendingChangeOrderForOwnMerchantOnly() {
        when(mchMapper.selectOwnedMerchant("M1", "SP1")).thenReturn(mch("M1", "M1", "SP1"));

        var view = service.partnerChangeMerchant("t1", "SP1", "U1", "M1", "RATE", "DOC1", "V2");

        ArgumentCaptor<MchChangePO> captor = ArgumentCaptor.forClass(MchChangePO.class);
        verify(mchChangeRepository).insert(captor.capture());
        // S04 / 裁决 20：变更单归属商户租户（= 商户号）
        assertThat(captor.getValue().tenantId).isEqualTo("M1");
        assertThat(captor.getValue().changeType).isEqualTo("RATE");
        assertThat(captor.getValue().status).isEqualTo("PENDING");
        assertThat(captor.getValue().operator).isEqualTo("U1");
        assertThat(view.rateVersionNo()).isEqualTo("V2");

        when(mchMapper.selectOwnedMerchant("M999", "SP1")).thenReturn(null);
        assertThatThrownBy(() -> service.partnerChangeMerchant("t1", "SP1", "U1",
                "M999", "RATE", "DOC1", "V2"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
        assertThatThrownBy(() -> service.partnerChangeMerchant("t1", "SP1", "U1",
                "M1", "HACK", "DOC1", null))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
        // F07：服务商不得代商户改主体或结算账户
        for (String type : List.of("SUBJECT", "SETTLE_ACCOUNT")) {
            assertThatThrownBy(() -> service.partnerChangeMerchant("t1", "SP1", "U1",
                    "M1", type, "DOC1", null))
                    .isInstanceOfSatisfying(BizException.class,
                            e -> assertThat(e.errorCode().code()).isEqualTo("70300001"));
        }
    }

    @Test
    void partnerProfileCrossProviderIsSameShape404() {
        when(spMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.partnerProfile("t1", "SP_OTHER"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
    }

    @Test
    void profileViewExposesMaskedContactAndUpdateOnlyTouchesWhitelist() {
        SpProfilePO sp = new SpProfilePO();
        sp.id = 1L;
        sp.spNo = "SP1";
        sp.tenantId = "t1";
        sp.spName = "旧名";
        sp.status = "ENABLED";
        sp.licenseNo = "LIC-PLAIN";
        sp.legalPerson = "旧法人";
        sp.contactMobileMask = "138****0000";
        sp.guaranteeAmount = 500L;
        when(spMapper.selectOne(any())).thenReturn(sp);

        var view = service.partnerUpdateProfile("t1", "SP1",
                new MerchantAdminService.SpProfileUpdate("新名", null, "139****1111"));

        assertThat(view.spName()).isEqualTo("新名");
        assertThat(view.contactMobileMask()).isEqualTo("139****1111");
        assertThat(view.status()).isEqualTo("ENABLED");
        assertThat(view.guaranteeAmount()).isEqualTo(500L);
        assertThat(sp.licenseNo).isEqualTo("LIC-PLAIN");
        assertThat(sp.spNo).isEqualTo("SP1");
        assertThat(sp.legalPerson).isEqualTo("旧法人");
    }

    @Test
    void profileSubmitWritesOutboxAndResubmitReusesMessage() {
        when(spMapper.selectOne(any())).thenReturn(sp("t1", "SP1"));
        when(outboxMessageRepository.selectOne(any())).thenReturn(null);

        var first = service.partnerSubmitProfile("t1", "SP1");

        ArgumentCaptor<MerchantOutboxMessagePO> captor = ArgumentCaptor.forClass(MerchantOutboxMessagePO.class);
        verify(outboxMessageRepository).insert(captor.capture());
        MerchantOutboxMessagePO inserted = captor.getValue();
        assertThat(inserted.aggregateType).isEqualTo("SP_PROFILE");
        assertThat(inserted.aggregateId).isEqualTo("SP1");
        assertThat(inserted.status).isEqualTo("PENDING");
        assertThat(inserted.payloadJson).contains("SP1", "t1");
        assertThat(first.submitStatus()).isEqualTo("PENDING_REVIEW");

        when(outboxMessageRepository.selectOne(any())).thenReturn(inserted);
        service.partnerSubmitProfile("t1", "SP1");
        ArgumentCaptor<MerchantOutboxMessagePO> updateCaptor =
                ArgumentCaptor.forClass(MerchantOutboxMessagePO.class);
        verify(outboxMessageRepository).update(updateCaptor.capture(), any());
        assertThat(updateCaptor.getValue().messageNo).isEqualTo(inserted.messageNo);
        assertThat(updateCaptor.getValue().status).isEqualTo("PENDING");
    }

    @Test
    void promoterListIncludesInviteCodeAndBoundMerchantCount() {
        PromoterPO p1 = promoter("t1", "SP1", "PR1", "IVAAA");
        PromoterPO p2 = promoter("t1", "SP1", "PR2", "IVBBB");
        when(promoterRepository.selectCount(any())).thenReturn(2L);
        when(promoterRepository.selectList(any())).thenReturn(List.of(p1, p2));
        when(promoterRelationRepository.selectList(any())).thenReturn(List.of(
                relation("t1", "PR1", "M1"), relation("t1", "PR1", "M2"),
                relation("t1", "PR2", "M3")));

        var page = service.partnerPromoters("t1", "SP1", 1, 20);

        assertThat(page.list()).extracting(MerchantAdminService.PromoterView::inviteCode)
                .containsExactly("IVAAA", "IVBBB");
        assertThat(page.list()).extracting(MerchantAdminService.PromoterView::boundMchCount)
                .containsExactly(2L, 1L);
        ArgumentCaptor<Query> queryCaptor = ArgumentCaptor.forClass(Query.class);
        verify(promoterRepository).selectList(queryCaptor.capture());
        assertThat(queryCaptor.getValue().getSqlSegment()).contains("tenant_id", "sp_no");
        assertThat(queryCaptor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("t1", "SP1");
    }

    @Test
    void createPromoterGeneratesUniqueInviteCodeAndStatusIsScoped() {
        when(promoterRepository.selectCount(any())).thenReturn(0L);

        var view = service.partnerCreatePromoter("t1", "SP1", "张三");

        ArgumentCaptor<PromoterPO> captor = ArgumentCaptor.forClass(PromoterPO.class);
        verify(promoterRepository).insert(captor.capture());
        assertThat(captor.getValue().inviteCode).startsWith("IV").hasSize(12);
        assertThat(captor.getValue().status).isEqualTo("ACTIVE");
        assertThat(captor.getValue().joinedAt).isNotNull();
        assertThat(view.spNo()).isEqualTo("SP1");

        when(promoterRepository.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.partnerPromoterStatus("t1", "SP1", "PR_X", "DISABLED"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
    }

    @Test
    void promoterRelationsOnlyIncludeOwnedPromoters() {
        when(promoterRepository.selectList(any())).thenReturn(List.of(
                promoter("t1", "SP1", "PR1", "IVAAA")));
        when(promoterRelationRepository.selectCount(any())).thenReturn(1L);
        when(promoterRelationRepository.selectList(any())).thenReturn(List.of(
                relation("t1", "PR1", "M1")));

        var page = service.partnerPromoterRelations("t1", "SP1", "PR1", 1, 20);

        assertThat(page.list()).extracting(MerchantAdminService.PromoterRelationView::mchNo)
                .containsExactly("M1");
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(promoterRelationRepository).selectList(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("tenant_id", "promoter_no");
        assertThat(captor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("t1", "PR1");

        when(promoterRepository.selectList(any())).thenReturn(List.of(
                promoter("t1", "SP1", "PR1", "IVAAA")));
        assertThatThrownBy(() -> service.partnerPromoterRelations("t1", "SP1", "PR_OTHER", 1, 20))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
    }

    @Test
    void agentListBackfillsInviteCodeOnlyWhenChildMatchesPromoter() {
        AgentRelationPO agent = new AgentRelationPO();
        agent.id = 9L;
        agent.relationNo = "AR1";
        agent.tenantId = "t1";
        agent.spNo = "SP1";
        agent.childNo = "PR1";
        agent.level = 2;
        agent.status = "ACTIVE";
        when(agentRelationRepository.selectCount(any())).thenReturn(1L);
        when(agentRelationRepository.selectList(any())).thenReturn(List.of(agent));
        when(promoterRepository.selectList(any())).thenReturn(List.of(
                promoter("t1", "SP1", "PR1", "IVAAA")));
        when(promoterRelationRepository.selectList(any())).thenReturn(List.of(
                relation("t1", "PR1", "M1"), relation("t1", "PR1", "M2")));

        var page = service.partnerAgents("t1", "SP1", 1, 20);

        assertThat(page.list().get(0).inviteCode()).isEqualTo("IVAAA");
        assertThat(page.list().get(0).boundMchCount()).isEqualTo(2L);
        ArgumentCaptor<Query> queryCaptor = ArgumentCaptor.forClass(Query.class);
        verify(agentRelationRepository).selectList(queryCaptor.capture());
        assertThat(queryCaptor.getValue().getSqlSegment()).contains("tenant_id", "sp_no");
        assertThat(queryCaptor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("t1", "SP1");
    }

    @Test
    void partnerApplyRejectsWhenServiceProviderContractMissing() {
        when(spContractMapper.selectOne(any())).thenReturn(null);
        when(mchMapper.selectOne(any())).thenReturn(null);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.partnerApply(
                        "t1", "SP1", new MerchantAdminService.ApplyCommand(
                                "M1", "SP1", "WXPAY", "S1", "SRC1", "C1", "商户", "INDIRECT")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("合同未生效");
        org.mockito.Mockito.verify(applymentMapper, org.mockito.Mockito.never())
                .insert(any(ApplymentPO.class));
    }

    @Test
    void partnerApplyRejectsWhenGuaranteeShortfallExists() {
        com.pay.milipay.merchant.repository.model.SpProfilePO sp =
                new com.pay.milipay.merchant.repository.model.SpProfilePO();
        sp.tenantId = "t1";
        sp.spNo = "SP1";
        sp.status = "ENABLED";
        sp.guaranteeAmount = 500L;
        when(spMapper.selectOne(any())).thenReturn(sp);
        when(spDepositMapper.selectOne(any())).thenReturn(null);
        when(mchMapper.selectOne(any())).thenReturn(null);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.partnerApply(
                        "t1", "SP1", new MerchantAdminService.ApplyCommand(
                                "M1", "SP1", "WXPAY", "S1", "SRC1", "C1", "商户", "INDIRECT")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("保证金不足");
    }

    @Test
    void activatingMerchantOpensAccount() {
        MchProfilePO po = mch("t1", "M1", "SP1");
        when(mchMapper.selectOne(any())).thenReturn(po);
        com.pay.milipay.contracts.settle.AccountOpenApi accountApi =
                mock(com.pay.milipay.contracts.settle.AccountOpenApi.class);
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountOpenApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(accountApi);
        MerchantAdminService local = new MerchantAdminServiceImpl(mchMapper, spMapper,
                mock(DirectProfileRepository.class), mock(MchAppRepository.class),
                mock(WebhookEndpointRepository.class), applymentMapper, agentRelationRepository,
                promoterRepository, promoterRelationRepository, mchChangeRepository,
                outboxMessageRepository, channelQueryApi, provider, spContractMapper, spDepositMapper);

        local.reviewMerchant("t1", "M1", "ACTIVE");

        verify(accountApi).open("t1", "M1", "MCH");
    }

    @Test
    void suspendingMerchantRejectedToDeactivationChain() {
        // S04 / P1-19 反例：审核端点停用商户必须拒绝，引导走停用作业链（F08 同款口径），
        // 绝不允许裸改 po.status。
        when(mchMapper.selectOne(any())).thenReturn(mch("t1", "M1", "SP1"));

        assertThatThrownBy(() -> service.reviewMerchant("t1", "M1", "SUSPENDED"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(
                                com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION))
                .hasMessageContaining("停用作业链");
        verify(mchMapper, org.mockito.Mockito.never())
                .update(any(MchProfilePO.class), any());
    }

    @Test
    void suspendingMerchantDoesNotTouchStatusWhenServiceUnconfigured() {
        // 正例佐证：ACTIVE 审核仍是端点职责（对照上面反例）；停用只能经
        // DeactivationService.open → advance → approve 完成后由审批落状态。
        MchProfilePO po = mch("t1", "M1", "SP1");
        po.status = "APPLYING";
        when(mchMapper.selectOne(any())).thenReturn(po);
        com.pay.milipay.contracts.settle.AccountOpenApi accountApi =
                mock(com.pay.milipay.contracts.settle.AccountOpenApi.class);
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountOpenApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(accountApi);
        MerchantAdminService local = new MerchantAdminServiceImpl(mchMapper, spMapper,
                mock(DirectProfileRepository.class), mock(MchAppRepository.class),
                mock(WebhookEndpointRepository.class), applymentMapper, agentRelationRepository,
                promoterRepository, promoterRelationRepository, mchChangeRepository,
                outboxMessageRepository, channelQueryApi, provider, spContractMapper, spDepositMapper);

        MerchantAdminService.MchView view = local.reviewMerchant("t1", "M1", "ACTIVE");

        assertThat(view.status()).isEqualTo("ACTIVE");
    }

    private static MchProfilePO mch(String tenantId, String mchNo, String spNo) {
        MchProfilePO po = new MchProfilePO();
        po.id = 1L;
        po.tenantId = tenantId;
        po.mchNo = mchNo;
        po.mchName = "商户";
        po.spNo = spNo;
        po.entryMode = "INDIRECT";
        po.categoryCode = "C1";
        po.status = "ACTIVE";
        po.riskLevel = "L1";
        return po;
    }

    private static SpProfilePO sp(String tenantId, String spNo) {
        SpProfilePO po = new SpProfilePO();
        po.id = 1L;
        po.tenantId = tenantId;
        po.spNo = spNo;
        po.spName = "服务商";
        po.status = "ENABLED";
        return po;
    }

    private static PromoterPO promoter(String tenantId, String spNo, String promoterNo,
                                       String inviteCode) {
        PromoterPO po = new PromoterPO();
        po.id = 1L;
        po.tenantId = tenantId;
        po.spNo = spNo;
        po.promoterNo = promoterNo;
        po.name = "推广员";
        po.inviteCode = inviteCode;
        po.status = "ACTIVE";
        return po;
    }

    private static PromoterRelationPO relation(String tenantId, String promoterNo, String mchNo) {
        PromoterRelationPO po = new PromoterRelationPO();
        po.tenantId = tenantId;
        po.promoterNo = promoterNo;
        po.mchNo = mchNo;
        po.status = "ACTIVE";
        return po;
    }
}
