package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.govern.ApprovalApi;
import com.pay.milipay.contracts.govern.CancellationGateApi;
import com.pay.milipay.merchant.repository.DeactivateOrderItemRepository;
import com.pay.milipay.merchant.repository.DeactivateOrderRepository;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.model.DeactivateOrderPO;
import com.pay.milipay.merchant.repository.model.DirectProfilePO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.service.DeactivationService.AdvanceCommand;
import com.pay.milipay.merchant.service.DeactivationService.Declaration;
import com.pay.milipay.merchant.service.DeactivationService.DeactivateType;
import com.pay.milipay.merchant.service.DeactivationService.Holder;
import com.pay.milipay.merchant.service.DeactivationService.InFlightItem;
import com.pay.milipay.merchant.service.DeactivationService.OpenCommand;
import com.pay.milipay.merchant.service.DeactivationService.ReportDecision;
import com.pay.milipay.merchant.service.DeactivationService.Stage;
import com.pay.milipay.merchant.service.DeactivationService.SubjectType;
import com.pay.milipay.merchant.service.impl.DeactivationServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** §5.5 / B-01 / AUD-18：六步固定顺序、在途有归属人、申报双人、报备去留、审批才改状态。 */
class DeactivationServiceTest {

    private DeactivateOrderRepository orderRepository;
    private MchProfileRepository mchRepository;
    private DirectProfileRepository directRepository;
    private CancellationGateApi gateApi;
    private DeactivationService service;

    @BeforeEach
    void setUp() {
        orderRepository = mock(DeactivateOrderRepository.class);
        mchRepository = mock(MchProfileRepository.class);
        directRepository = mock(DirectProfileRepository.class);
        gateApi = mock(CancellationGateApi.class);
        when(gateApi.evaluate(any(), any(), any())).thenReturn(
                new CancellationGateApi.Verdict(true, "六闸全部通过", List.of()));
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<CancellationGateApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(gateApi);
        service = new DeactivationServiceImpl(orderRepository,
                mock(DeactivateOrderItemRepository.class), mchRepository, directRepository, provider);
        when(orderRepository.insert(any())).thenReturn(1);
        when(orderRepository.updateById(any())).thenReturn(1);
        when(orderRepository.selectCount(any())).thenReturn(0L);
        when(mchRepository.update(any(), any())).thenReturn(1);
    }

    private OpenCommand openMch() {
        return new OpenCommand(SubjectType.MCH, DeactivateType.SUSPEND, "T1", "M1",
                "RISK", "风控要求", "u1", "PLATFORM", "AP1");
    }

    private DeactivateOrderPO order(int stage, String status) {
        DeactivateOrderPO po = new DeactivateOrderPO();
        po.opNo = "DO1";
        po.subjectType = "MCH";
        po.deactivateType = "SUSPEND";
        po.tenantId = "T1";
        po.subjectNo = "M1";
        po.stage = stage;
        po.status = status;
        po.submitter = "u1";
        po.inflightOwnerOk = 0;
        po.combineClosed = 1;
        po.settlementCleared = 0;
        return po;
    }

    @Test
    void openCreatesDraftWithoutChangingSubjectStatus() {
        DeactivationService.OrderView view = service.open(openMch());

        assertThat(view.status()).isEqualTo("DRAFT");
        assertThat(view.stage()).isEqualTo(1);
        // 发起阶段绝不能改商户状态（禁止裸改 status）
        org.mockito.Mockito.verify(mchRepository, org.mockito.Mockito.never())
                .update(any(), any());
    }

    @Test
    void openRejectsMissingReasonCode() {
        assertThatThrownBy(() -> service.open(new OpenCommand(SubjectType.MCH,
                DeactivateType.SUSPEND, "T1", "M1", null, null, "u1", "PLATFORM", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("原因码");
    }

    @Test
    void openRejectsDuplicateActiveOrder() {
        when(orderRepository.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service.open(openMch()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("进行中的停用作业单");
    }

    @Test
    void directMerchantOpenRequiresCombineClosed() {
        DirectProfilePO direct = new DirectProfilePO();
        direct.combinePayEnabled = 1;
        when(directRepository.selectOne(any())).thenReturn(direct);

        assertThatThrownBy(() -> service.open(new OpenCommand(SubjectType.DM,
                DeactivateType.SUSPEND, "T1", "M1", "RISK", "风控", "u1", "PLATFORM", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("关合单");
    }

    @Test
    void stageCannotSkip() {
        when(orderRepository.selectOne(any())).thenReturn(order(1, "DRAFT"));

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.DECLARATION,
                List.of(), null, null, List.of(), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("逐级推进");
    }

    @Test
    void stage1FreezesEntry() {
        when(orderRepository.selectOne(any())).thenReturn(order(1, "DRAFT"));

        DeactivationService.OrderView view = service.advance(new AdvanceCommand("DO1",
                Stage.IN_FLIGHT, List.of(), null, null, List.of(), "u1"));
        assertThat(view.stage()).isEqualTo(2);
        assertThat(view.frozenAt()).isNotNull();
    }

    @Test
    void stage2RejectsInflightWithoutOwner() {
        when(orderRepository.selectOne(any())).thenReturn(order(2, "IN_PROGRESS"));

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.DECLARATION,
                List.of(new InFlightItem("PAY", "P1", 1000L, 3, null, "PAYING")),
                null, null, List.of(), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("缺少归属人");
    }

    @Test
    void stage2AllowsInflightWithOwner() {
        when(orderRepository.selectOne(any())).thenReturn(order(2, "IN_PROGRESS"));

        DeactivationService.OrderView view = service.advance(new AdvanceCommand("DO1",
                Stage.DECLARATION,
                List.of(new InFlightItem("PAY", "P1", 1000L, 3, "u9", "PAYING")),
                null, null, List.of(), "u1"));
        assertThat(view.stage()).isEqualTo(3);
        assertThat(view.inflightOwnerOk()).isTrue();
    }

    @Test
    void declarationRequiresChannelEvidence() {
        when(orderRepository.selectOne(any())).thenReturn(order(3, "IN_PROGRESS"));

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.HOLDER,
                List.of(), new Declaration("PAY", "P1", "SUCCESS", null, "u1", "u2"),
                null, List.of(), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("渠道侧核实证据");
    }

    @Test
    void declarationRequiresTwoPeople() {
        when(orderRepository.selectOne(any())).thenReturn(order(3, "IN_PROGRESS"));

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.HOLDER,
                List.of(), new Declaration("PAY", "P1", "SUCCESS", "EV1", "u1", "u1"),
                null, List.of(), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("双人");
    }

    @Test
    void holderRequiresAllFour() {
        when(orderRepository.selectOne(any())).thenReturn(order(4, "IN_PROGRESS"));

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.REPORT_DISPOSITION,
                List.of(), null, new Holder("u1", "u2", null, "u4"), List.of(), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("四项承接岗位");
    }

    @Test
    void serviceProviderRequiresPerSourceReportList() {
        DeactivateOrderPO sp = order(5, "IN_PROGRESS");
        sp.subjectType = "SP";
        when(orderRepository.selectOne(any())).thenReturn(sp);

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.READONLY,
                List.of(), null, null, List.of(), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("逐号源");
    }

    @Test
    void keepDecisionRequiresDeadline() {
        when(orderRepository.selectOne(any())).thenReturn(order(5, "IN_PROGRESS"));

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.READONLY,
                List.of(), null, null,
                List.of(new ReportDecision("S1", "KEEP", null, null, "u1", "AP1", null)), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("保留到期日");
    }

    @Test
    void revokeDecisionRequiresReceiptAndApproval() {
        when(orderRepository.selectOne(any())).thenReturn(order(5, "IN_PROGRESS"));

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.READONLY,
                List.of(), null, null,
                List.of(new ReportDecision("S1", "REVOKE", null, null, "u1", "AP1", null)), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("回执号");
    }

    @Test
    void revokeRejectsWhenApprovalGateNotWired() {
        // S09：审批契约未装配保持 fail-closed（与既有口径一致）
        when(orderRepository.selectOne(any())).thenReturn(order(5, "IN_PROGRESS"));

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.READONLY,
                List.of(), null, null,
                List.of(new ReportDecision("S1", "REVOKE", null, "RCPT1", "u1", "AP1", null)), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批服务未装配");
    }

    @Test
    void revokeWithoutApprovalNoCreatesApprovalBoundToOpNo() {
        // S09 两段式：未携带审批单号 → 创建审批单（ref_no=作业单 opNo）并拒绝推进
        when(orderRepository.selectOne(any())).thenReturn(order(5, "IN_PROGRESS"));
        ApprovalApi approvalApi = injectApprovalApi();
        when(approvalApi.createApproval(any())).thenReturn("AP9");

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.READONLY,
                List.of(), null, null,
                List.of(new ReportDecision("S1", "REVOKE", null, "RCPT1", "u1", null, null)), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单已创建 AP9")
                .hasMessageContaining("DO1");

        org.mockito.ArgumentCaptor<ApprovalApi.CreateCommand> command =
                org.mockito.ArgumentCaptor.forClass(ApprovalApi.CreateCommand.class);
        org.mockito.Mockito.verify(approvalApi).createApproval(command.capture());
        assertThat(command.getValue().bizType()).isEqualTo("DEACTIVATE_REVOKE");
        assertThat(command.getValue().refNo()).isEqualTo("DO1");
        // 拒绝发生在阶段推进之前，作业单保持原阶段
        org.mockito.Mockito.verify(orderRepository, org.mockito.Mockito.never()).updateById(any());
    }

    @Test
    void revokeReusesPendingApprovalInsteadOfCreatingDraft() {
        // 39 号清单遗留 5：重复发起 → 复用未决审批单号提示，不再重复建 DRAFT
        when(orderRepository.selectOne(any())).thenReturn(order(5, "IN_PROGRESS"));
        ApprovalApi approvalApi = injectApprovalApi();
        when(approvalApi.findPendingByRef("DEACTIVATE_REVOKE", "DO1")).thenReturn("AP5");

        assertThatThrownBy(() -> service.advance(new AdvanceCommand("DO1", Stage.READONLY,
                List.of(), null, null,
                List.of(new ReportDecision("S1", "REVOKE", null, "RCPT1", "u1", null, null)), "u1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未决撤销报备审批单 AP5")
                .hasMessageContaining("勿重复发起");

        org.mockito.Mockito.verify(approvalApi, org.mockito.Mockito.never()).createApproval(any());
        org.mockito.Mockito.verify(orderRepository, org.mockito.Mockito.never()).updateById(any());
    }

    @Test
    void revokeWithApprovedApprovalAdvancesAndMarksExecuted() {
        // S09：审批通过后推进 → assertApproved 绑定校验（biz_type + ref_no=opNo）+ markExecuted 防重放
        when(orderRepository.selectOne(any())).thenReturn(order(5, "IN_PROGRESS"));
        ApprovalApi approvalApi = injectApprovalApi();

        DeactivationService.OrderView view = service.advance(new AdvanceCommand("DO1",
                Stage.READONLY, List.of(), null, null,
                List.of(new ReportDecision("S1", "REVOKE", null, "RCPT1", "u1", "AP1", null)), "u1"));

        assertThat(view.stage()).isEqualTo(6);
        org.mockito.Mockito.verify(approvalApi)
                .assertApproved("DEACTIVATE_REVOKE", "DO1", "AP1");
        org.mockito.Mockito.verify(approvalApi).markExecuted("AP1");
    }

    private ApprovalApi injectApprovalApi() {
        ApprovalApi approvalApi = org.mockito.Mockito.mock(ApprovalApi.class);
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<ApprovalApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(approvalApi);
        ReflectionTestUtils.setField(service, "approvalApiProvider", provider);
        return approvalApi;
    }

    @Test
    void approveChangesStatusOnlyAfterAllStages() {
        DeactivateOrderPO po = order(6, "PENDING_APPROVAL");
        when(orderRepository.selectOne(any())).thenReturn(po);
        MchProfilePO mch = new MchProfilePO();
        mch.id = 1L;
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.status = "ACTIVE";
        when(mchRepository.selectOne(any())).thenReturn(mch);

        DeactivationService.OrderView view = service.approve("DO1", "u2", true, "同意");

        assertThat(view.status()).isEqualTo("COMPLETED");
        assertThat(mch.status).isEqualTo("SUSPENDED");
    }

    @Test
    void approveRejectsSamePerson() {
        when(orderRepository.selectOne(any())).thenReturn(order(6, "PENDING_APPROVAL"));

        assertThatThrownBy(() -> service.approve("DO1", "u1", true, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不能与发起人相同");
    }

    @Test
    void rejectionDoesNotTouchSubject() {
        DeactivateOrderPO po = order(6, "PENDING_APPROVAL");
        when(orderRepository.selectOne(any())).thenReturn(po);

        DeactivationService.OrderView view = service.approve("DO1", "u2", false, "驳回");

        assertThat(view.status()).isEqualTo("REJECTED");
        org.mockito.Mockito.verify(mchRepository, org.mockito.Mockito.never())
                .update(any(), any());
    }

    @Test
    void readonlyAllowlistCoversExistingPerformanceWrites() {
        // ⑥ 之后：退款、对账处置、在途处理仍是允许的既有履约写
        assertThat(DeactivationService.readonlyAllowlisted("REFUND", "APPLY")).isTrue();
        assertThat(DeactivationService.readonlyAllowlisted("RECON", "HANDLE")).isTrue();
        assertThat(DeactivationService.readonlyAllowlisted("TRADE", "DISPOSE")).isTrue();
        // 新业务写一律拒绝
        assertThat(DeactivationService.readonlyAllowlisted("TRADE", "CREATE")).isFalse();
        assertThat(DeactivationService.readonlyAllowlisted("MERCHANT", "APPLY")).isFalse();
        assertThat(DeactivationService.readonlyAllowlisted(null, "X")).isFalse();
    }

    @Test
    void serviceProviderDeactivationWritesStatusAndDisablesAccounts() {
        DeactivateOrderPO po = order(6, "PENDING_APPROVAL");
        po.subjectType = "SP";
        po.tenantId = "SP1";
        po.subjectNo = "SP1";
        po.deactivateType = "SUSPEND";
        when(orderRepository.selectOne(any())).thenReturn(po);

        com.pay.milipay.merchant.repository.SpProfileRepository spRepo =
                mock(com.pay.milipay.merchant.repository.SpProfileRepository.class);
        com.pay.milipay.merchant.repository.model.SpProfilePO sp =
                new com.pay.milipay.merchant.repository.model.SpProfilePO();
        sp.id = 1L;
        sp.tenantId = "SP1";
        sp.spNo = "SP1";
        sp.status = "ENABLED";
        when(spRepo.selectOne(any())).thenReturn(sp);
        com.pay.milipay.contracts.identity.IdentityApi identity =
                mock(com.pay.milipay.contracts.identity.IdentityApi.class);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.identity.IdentityApi>
                identityProvider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(identityProvider.getIfAvailable()).thenReturn(identity);
        org.springframework.test.util.ReflectionTestUtils.setField(
                service, "spProfileRepository", spRepo);
        org.springframework.test.util.ReflectionTestUtils.setField(
                service, "identityApiProvider", identityProvider);

        service.approve("DO1", "u2", true, "停用");

        assertThat(sp.status).isEqualTo("DISABLED");
        // §5.5.3：停用（非清退/注销）时账号仍可用，自行履约退款/对账；租户状态负责只读。
        org.mockito.Mockito.verify(identity, org.mockito.Mockito.never())
                .disableOwnerAccounts("SP1", "SP", "SP1", "SP_DISABLED", "u2");
    }

    @Test
    void cancelClearsMerchantWithTimestamp() {
        DeactivateOrderPO po = order(6, "PENDING_APPROVAL");
        po.deactivateType = "CANCEL";
        when(orderRepository.selectOne(any())).thenReturn(po);
        MchProfilePO mch = new MchProfilePO();
        mch.id = 1L;
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.status = "ACTIVE";
        when(mchRepository.selectOne(any())).thenReturn(mch);

        service.approve("DO1", "u2", true, "注销");
        assertThat(mch.status).isEqualTo("CLEARED");
        assertThat(mch.canceledAt).isNotNull();
    }

    @Test
    void cancelIsRejectedWhenCancellationGatesFail() {
        DeactivateOrderPO po = order(6, "PENDING_APPROVAL");
        po.deactivateType = "CANCEL";
        when(orderRepository.selectOne(any())).thenReturn(po);
        MchProfilePO mch = new MchProfilePO();
        mch.id = 1L;
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.status = "ACTIVE";
        when(mchRepository.selectOne(any())).thenReturn(mch);
        when(gateApi.evaluate(any(), any(), any())).thenReturn(new CancellationGateApi.Verdict(
                false, "注销被拒绝：[1 无未收敛支付] 存在在途支付 3 笔",
                List.of(new CancellationGateApi.GateVerdict(1, "无未收敛支付", false,
                        List.of(), "存在在途支付 3 笔"))));

        assertThatThrownBy(() -> service.approve("DO1", "u2", true, "注销"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("注销被拒绝");
        assertThat(mch.status).isEqualTo("ACTIVE");
    }

    @Test
    void serviceProviderCannotInitiateClearOrCancel() {
        for (DeactivateType type : List.of(DeactivateType.CLEAR, DeactivateType.CANCEL)) {
            OpenCommand command = new OpenCommand(SubjectType.MCH, type, "T1", "M1",
                    "RISK", "风控", "u1", "SELF", null);
            assertThatThrownBy(() -> service.openForServiceProvider(command, "SP1"))
                    .isInstanceOf(BizException.class)
                    .hasMessageContaining("只能发起停用");
        }
        org.mockito.Mockito.verify(orderRepository, org.mockito.Mockito.never()).insert(any());
    }

    @Test
    void serviceProviderCanOnlyOpenForOwnMerchant() {
        MchProfilePO owned = new MchProfilePO();
        owned.tenantId = "T1";
        owned.mchNo = "M1";
        owned.spNo = "SP1";
        when(mchRepository.selectOne(any())).thenReturn(owned);

        DeactivationService.OrderView view = service.openForServiceProvider(openMch(), "SP1");

        assertThat(view.status()).isEqualTo("DRAFT");
    }

    @Test
    void serviceProviderCannotOpenForOtherMerchantsAndLeavesNoOrder() {
        MchProfilePO other = new MchProfilePO();
        other.tenantId = "T1";
        other.mchNo = "M1";
        other.spNo = "SP2";
        when(mchRepository.selectOne(any())).thenReturn(other);

        assertThatThrownBy(() -> service.openForServiceProvider(openMch(), "SP1"))
                .isInstanceOf(BizException.class);
        org.mockito.Mockito.verify(orderRepository, org.mockito.Mockito.never()).insert(any());
    }

    @Test
    void serviceProviderCannotOpenForMissingMerchant() {
        when(mchRepository.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.openForServiceProvider(openMch(), "SP1"))
                .isInstanceOf(BizException.class);
        org.mockito.Mockito.verify(orderRepository, org.mockito.Mockito.never()).insert(any());
    }

    @Test
    void serviceProviderEntryRejectsNonMerchantSubject() {
        OpenCommand dm = new OpenCommand(SubjectType.DM, DeactivateType.SUSPEND, "T1", "M1",
                "RISK", "风控", "u1", "SELF", null);

        assertThatThrownBy(() -> service.openForServiceProvider(dm, "SP1"))
                .isInstanceOf(BizException.class);
        org.mockito.Mockito.verify(orderRepository, org.mockito.Mockito.never()).insert(any());
    }

    // ===== P1-18：TENANT 审批通过必须触发租户状态机（§14.0） =====

    private DeactivateOrderPO tenantOrder(String deactivateType) {
        DeactivateOrderPO po = order(6, "PENDING_APPROVAL");
        po.subjectType = "TENANT";
        po.tenantId = "T1";
        po.subjectNo = "T1";
        po.deactivateType = deactivateType;
        po.reason = "风控要求";
        return po;
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.TenantLifecycleApi> lifecycleProvider(
            com.pay.milipay.contracts.govern.TenantLifecycleApi api) {
        org.springframework.beans.factory.ObjectProvider<
                com.pay.milipay.contracts.govern.TenantLifecycleApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(api);
        ReflectionTestUtils.setField(service, "tenantLifecycleApiProvider", provider);
        return provider;
    }

    @Test
    void tenantApproveSuspensionTransitionsLifecycleToFrozen() {
        DeactivateOrderPO po = tenantOrder("SUSPEND");
        when(orderRepository.selectOne(any())).thenReturn(po);
        com.pay.milipay.contracts.govern.TenantLifecycleApi lifecycle =
                mock(com.pay.milipay.contracts.govern.TenantLifecycleApi.class);
        lifecycleProvider(lifecycle);

        DeactivationService.OrderView view = service.approve("DO1", "u2", true, "同意");

        // SUSPEND（停用档）→ FROZEN，租户号取 subjectNo
        org.mockito.Mockito.verify(lifecycle).transitionTo(
                org.mockito.Mockito.eq("T1"), org.mockito.Mockito.eq("FROZEN"), any());
        assertThat(view.status()).isEqualTo("COMPLETED");
    }

    @Test
    void tenantApproveCancelTransitionsLifecycleToClosedWithRemark() {
        DeactivateOrderPO po = tenantOrder("CANCEL");
        po.reason = null;
        when(orderRepository.selectOne(any())).thenReturn(po);
        com.pay.milipay.contracts.govern.TenantLifecycleApi lifecycle =
                mock(com.pay.milipay.contracts.govern.TenantLifecycleApi.class);
        org.mockito.ArgumentCaptor<String> remark =
                org.mockito.ArgumentCaptor.forClass(String.class);
        lifecycleProvider(lifecycle);

        service.approve("DO1", "u2", true, "注销");

        // CANCEL（注销）→ CLOSED，且必须带非空注销原因（状态机对 CLOSED 要求 remark）
        org.mockito.Mockito.verify(lifecycle).transitionTo(
                org.mockito.Mockito.eq("T1"), org.mockito.Mockito.eq("CLOSED"), remark.capture());
        assertThat(remark.getValue()).isNotBlank();
        org.mockito.ArgumentCaptor<DeactivateOrderPO> saved =
                org.mockito.ArgumentCaptor.forClass(DeactivateOrderPO.class);
        org.mockito.Mockito.verify(orderRepository).updateById(saved.capture());
        assertThat(saved.getValue().status).isEqualTo("COMPLETED");
    }

    @Test
    void tenantLifecycleFailureKeepsOrderPending() {
        DeactivateOrderPO po = tenantOrder("SUSPEND");
        when(orderRepository.selectOne(any())).thenReturn(po);
        com.pay.milipay.contracts.govern.TenantLifecycleApi lifecycle =
                mock(com.pay.milipay.contracts.govern.TenantLifecycleApi.class);
        org.mockito.Mockito.doThrow(new BizException(
                com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                "TRIAL -> FROZEN 非法")).when(lifecycle)
                .transitionTo(any(), any(), any());
        lifecycleProvider(lifecycle);

        assertThatThrownBy(() -> service.approve("DO1", "u2", true, "同意"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("非法");
        // 状态机迁移失败：作业单不置 COMPLETED，保持 PENDING_APPROVAL 可重试
        org.mockito.Mockito.verify(orderRepository, org.mockito.Mockito.never()).updateById(any());
    }

    @Test
    void tenantLifecycleApiNotWiredRejectsTenantApprove() {
        DeactivateOrderPO po = tenantOrder("SUSPEND");
        when(orderRepository.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service.approve("DO1", "u2", true, "同意"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("租户生命周期服务未装配");
        org.mockito.Mockito.verify(orderRepository, org.mockito.Mockito.never()).updateById(any());
    }
}
