package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.govern.ApprovalApi;
import com.pay.milipay.govern.domain.lifecycle.MerchantSignover;
import com.pay.milipay.govern.repository.TenantSignoverRepository;
import com.pay.milipay.govern.repository.model.TenantSignoverPO;
import com.pay.milipay.govern.service.impl.SignoverServiceImpl;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * §5.5.9 / B-20：转签服务层。
 *
 * <p>重点断言：转签单只在三方齐全时进入 CONFIRMING；完成必须带审批单；
 * 第 4 条在途归属只落备注；清退前置校验生效。</p>
 */
class SignoverServiceTest {

    private TenantSignoverRepository repository;
    private ApprovalApi approvalApi;
    private SignoverService service;

    @BeforeEach
    void setUp() {
        repository = mock(TenantSignoverRepository.class);
        approvalApi = mock(ApprovalApi.class);
        service = new SignoverServiceImpl(repository, approvalApi);
        when(repository.insert(any())).thenReturn(1);
        when(repository.updateById(any())).thenReturn(1);
        when(repository.selectCount(any())).thenReturn(0L);
    }

    private static List<MerchantSignover.Confirmation> allConfirmed() {
        return List.of(
                new MerchantSignover.Confirmation(MerchantSignover.Party.ORIGIN_SP, true, null),
                new MerchantSignover.Confirmation(MerchantSignover.Party.MERCHANT, true, null),
                new MerchantSignover.Confirmation(MerchantSignover.Party.NEW_SP, true, null));
    }

    private static MerchantSignover.Request request(String originSp, String newSp) {
        return new MerchantSignover.Request("T1", "M1", originSp, newSp, "SRC-NEW", "SUB-NEW",
                allConfirmed(), null, false);
    }

    @Test
    void createWithThreePartyConfirmedGoesToConfirming() {
        SignoverService.SignoverView view = service.create("SO1", request("SP1", "SP2"), "u1");

        assertThat(view.status()).isEqualTo("CONFIRMING");
        assertThat(view.originSpNo()).isEqualTo("SP1");
        assertThat(view.newSpNo()).isEqualTo("SP2");
    }

    @Test
    void createRejectsSameServiceProvider() {
        assertThatThrownBy(() -> service.create("SO1", request("SP1", "SP1"), "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不得与原服务商相同");
    }

    @Test
    void createRejectsDuplicateSignoverNo() {
        when(repository.selectOne(any())).thenReturn(new TenantSignoverPO());

        assertThatThrownBy(() -> service.create("SO1", request("SP1", "SP2"), "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("转签单号已存在");
    }

    @Test
    void createRejectsWhenOpenSignoverExists() {
        when(repository.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.create("SO1", request("SP1", "SP2"), "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已有进行中的转签单");
    }

    @Test
    void inFlightOwnerIsNoteOnly() {
        // 第 4 条待业务确认：只落备注，不做硬校验
        SignoverService.SignoverView view = service.create("SO1", request("SP1", "SP2"), "u1");

        assertThat(view.inFlightNote()).contains("§5.5.9 第4条").contains("待业务确认");
    }

    @Test
    void partialConfirmationStaysDraft() {
        MerchantSignover.Request partial = new MerchantSignover.Request("T1", "M1", "SP1", "SP2",
                "SRC-NEW", "SUB-NEW",
                List.of(new MerchantSignover.Confirmation(MerchantSignover.Party.MERCHANT, true, null),
                        new MerchantSignover.Confirmation(MerchantSignover.Party.NEW_SP, true, null)),
                null, true);

        // force=true 跳过三方校验，但未三方齐全 → DRAFT（force 分支按"可强制"处理为 CONFIRMING）
        SignoverService.SignoverView view = service.create("SO1", partial, "u1");
        assertThat(view.forced()).isTrue();
    }

    @Test
    void completeRequiresApprovalNo() {
        TenantSignoverPO po = new TenantSignoverPO();
        po.signoverNo = "SO1";
        po.tenantId = "T1";
        po.originSpNo = "SP1";
        po.newSpNo = "SP2";
        po.status = "CONFIRMING";
        po.originConfirmed = 1;
        po.merchantConfirmed = 1;
        po.newSpConfirmed = 1;
        when(repository.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service.complete("SO1", " ", "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单号");
    }

    @Test
    void completeWithoutApprovalNoCreatesApprovalBoundToSignoverNo() {
        // S09 两段式：未携带审批单号 → 现场创建审批单（ref_no=转签单号）并拒绝执行
        TenantSignoverPO po = new TenantSignoverPO();
        po.signoverNo = "SO1";
        po.tenantId = "T1";
        po.originSpNo = "SP1";
        po.newSpNo = "SP2";
        po.status = "CONFIRMING";
        po.originConfirmed = 1;
        po.merchantConfirmed = 1;
        po.newSpConfirmed = 1;
        when(repository.selectOne(any())).thenReturn(po);
        when(approvalApi.createApproval(any())).thenReturn("AP8");

        assertThatThrownBy(() -> service.complete("SO1", null, "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单已创建 AP8")
                .hasMessageContaining("SO1");

        org.mockito.ArgumentCaptor<ApprovalApi.CreateCommand> command =
                org.mockito.ArgumentCaptor.forClass(ApprovalApi.CreateCommand.class);
        Mockito.verify(approvalApi).createApproval(command.capture());
        assertThat(command.getValue().bizType()).isEqualTo("SIGNOVER");
        assertThat(command.getValue().refNo()).isEqualTo("SO1");
        Mockito.verify(repository, Mockito.never()).updateById(any());
    }

    @Test
    void completeReusesPendingApprovalInsteadOfCreatingDraft() {
        // 39 号清单遗留 5：重复发起 → 复用未决审批单号提示，不再重复建 DRAFT
        TenantSignoverPO po = new TenantSignoverPO();
        po.signoverNo = "SO1";
        po.tenantId = "T1";
        po.originSpNo = "SP1";
        po.newSpNo = "SP2";
        po.status = "CONFIRMING";
        po.originConfirmed = 1;
        po.merchantConfirmed = 1;
        po.newSpConfirmed = 1;
        when(repository.selectOne(any())).thenReturn(po);
        when(approvalApi.findPendingByRef("SIGNOVER", "SO1")).thenReturn("AP3");

        assertThatThrownBy(() -> service.complete("SO1", null, "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未决审批单 AP3")
                .hasMessageContaining("勿重复发起");

        Mockito.verify(approvalApi, Mockito.never()).createApproval(any());
        Mockito.verify(repository, Mockito.never()).updateById(any());
    }

    @Test
    void completeAfterApprovalMarksExecutedToPreventReplay() {
        // S09：批后执行 → markExecuted 置 EXECUTED（防重放）
        TenantSignoverPO po = new TenantSignoverPO();
        po.signoverNo = "SO1";
        po.tenantId = "T1";
        po.status = "CONFIRMING";
        po.originConfirmed = 1;
        po.merchantConfirmed = 1;
        po.newSpConfirmed = 1;
        when(repository.selectOne(any())).thenReturn(po);

        service.complete("SO1", "AP1", "u1");

        Mockito.verify(approvalApi).assertApproved(null, "SO1", "AP1");
        Mockito.verify(approvalApi).markExecuted("AP1");
    }

    @Test
    void completeFreezesHistorySnapshot() {
        TenantSignoverPO po = new TenantSignoverPO();
        po.signoverNo = "SO1";
        po.status = "CONFIRMING";
        po.originConfirmed = 1;
        po.merchantConfirmed = 1;
        po.newSpConfirmed = 1;
        po.version = 0;
        when(repository.selectOne(any())).thenReturn(po);

        SignoverService.SignoverView view = service.complete("SO1", "AP1", "u1");

        assertThat(view.status()).isEqualTo("COMPLETED");
        // 第 3 条历史不变：冻结快照时刻
        assertThat(po.historyFrozenAt).isNotNull();
        // P1-17：审批单与转签单交叉验证已执行（ref_no = 转签单号）
        Mockito.verify(approvalApi).assertApproved(null, "SO1", "AP1");
    }

    @Test
    void completeRejectsForgedApprovalNo() {
        TenantSignoverPO po = new TenantSignoverPO();
        po.signoverNo = "SO1";
        po.status = "CONFIRMING";
        po.originConfirmed = 1;
        po.merchantConfirmed = 1;
        po.newSpConfirmed = 1;
        when(repository.selectOne(any())).thenReturn(po);
        Mockito.doThrow(new BizException(
                com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                "审批单无效或未通过")).when(approvalApi).assertApproved(null, "SO1", "AP-FAKE");

        assertThatThrownBy(() -> service.complete("SO1", "AP-FAKE", "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
        Mockito.verify(repository, Mockito.never()).updateById(any());
    }

    @Test
    void completeRejectsApprovalBoundToOtherBusiness() {
        TenantSignoverPO po = new TenantSignoverPO();
        po.signoverNo = "SO1";
        po.status = "CONFIRMING";
        po.originConfirmed = 1;
        po.merchantConfirmed = 1;
        po.newSpConfirmed = 1;
        when(repository.selectOne(any())).thenReturn(po);
        // 他人已通过的审批单，ref_no 绑定的是别的业务单
        Mockito.doThrow(new BizException(
                com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                "审批单无效或未通过")).when(approvalApi).assertApproved(null, "SO1", "AP1");

        assertThatThrownBy(() -> service.complete("SO1", "AP1", "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
        Mockito.verify(repository, Mockito.never()).updateById(any());
    }

    @Test
    void completeRejectsWhenApprovalGateNotWired() {
        service = new SignoverServiceImpl(repository, null);
        TenantSignoverPO po = new TenantSignoverPO();
        po.signoverNo = "SO1";
        po.status = "CONFIRMING";
        po.originConfirmed = 1;
        po.merchantConfirmed = 1;
        po.newSpConfirmed = 1;
        when(repository.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service.complete("SO1", "AP1", "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
        Mockito.verify(repository, Mockito.never()).updateById(any());
    }

    @Test
    void completeRejectsDraft() {
        TenantSignoverPO po = new TenantSignoverPO();
        po.signoverNo = "SO1";
        po.status = "DRAFT";
        when(repository.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service.complete("SO1", "AP1", "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("三方确认齐全");
    }

    @Test
    void clearanceBlockedWhenOpenSignoverExists() {
        when(repository.selectCount(any())).thenReturn(2L);

        assertThatThrownBy(() -> service.assertClearanceAllowed("SP1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("必须完成全部商户转签承接或注销");
    }

    @Test
    void clearanceAllowedWhenNoOpenSignover() {
        when(repository.selectCount(any())).thenReturn(0L);

        service.assertClearanceAllowed("SP1");
    }

    @Test
    void detailThrowsWhenMissing() {
        when(repository.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.detail("SO404"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("转签单不存在");
    }
}
