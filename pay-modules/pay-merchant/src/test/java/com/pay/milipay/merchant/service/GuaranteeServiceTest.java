package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.ApprovalApi;
import com.pay.milipay.merchant.repository.GuaranteeFlowRepository;
import com.pay.milipay.merchant.repository.MerchantOutboxMessageRepository;
import com.pay.milipay.merchant.repository.SpDepositRepository;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.model.GuaranteeFlowPO;
import com.pay.milipay.merchant.repository.model.SpDepositPO;
import com.pay.milipay.merchant.service.impl.GuaranteeServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class GuaranteeServiceTest {

    private final SpDepositRepository depositMapper = mock(SpDepositRepository.class);
    private final SpProfileRepository spMapper = mock(SpProfileRepository.class);
    private final GuaranteeFlowRepository flowMapper = mock(GuaranteeFlowRepository.class);
    private final MerchantOutboxMessageRepository outboxMapper =
            mock(MerchantOutboxMessageRepository.class);
    private final PlatformTransactionManager tenant = mock(PlatformTransactionManager.class);
    private final PlatformTransactionManager platform = mock(PlatformTransactionManager.class);
    private ApprovalApi approvalApi;

    private GuaranteeService service;

    @BeforeEach
    void setUp() {
        when(tenant.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(platform.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        approvalApi = mock(ApprovalApi.class);
        service = new GuaranteeServiceImpl(depositMapper, spMapper, flowMapper, outboxMapper,
                new ObjectMapper(), tenant, platform);
        // P1-17：装配审批单交叉校验契约（生产由 pay-govern 的 ApprovalGateServiceImpl 提供）
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<ApprovalApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(approvalApi);
        ReflectionTestUtils.setField(service, "approvalApiProvider", provider);
    }

    @Test
    void pay_increases_amount_and_balance_and_writes_flow() {
        SpDepositPO deposit = deposit(1000, 0, 0, 0, 1000);
        when(depositMapper.selectOne(any())).thenReturn(deposit);

        GuaranteeFlowPO flow = service.pay("T1", "SP1", 500, "REF1", "U1");

        assertThat(deposit.amount).isEqualTo(1500);
        assertThat(deposit.balance).isEqualTo(1500);
        assertThat(flow.bizType).isEqualTo("PAY");
        assertThat(flow.balanceAfter).isEqualTo(1500);
        verify(flowMapper).insert(flow);
    }

    @Test
    void freeze_rejects_when_available_insufficient() {
        when(depositMapper.selectOne(any())).thenReturn(deposit(100, 0, 0, 0, 100));

        assertThatThrownBy(() -> service.freeze("T1", "SP1", 500, "REF1", "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("余额不足");
    }

    @Test
    void deduct_requires_approval_and_frozen_amount() {
        when(depositMapper.selectOne(any())).thenReturn(deposit(1000, 300, 0, 0, 700));

        assertThatThrownBy(() -> service.deduct("T1", "SP1", 100, "REF1", null, "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单");

        GuaranteeFlowPO flow = service.deduct("T1", "SP1", 100, "REF1", "AP1", "U1");
        assertThat(flow.bizType).isEqualTo("DEDUCT");
        // P1-17：审批单与业务参考号交叉验证已执行
        Mockito.verify(approvalApi).assertApproved(null, "REF1", "AP1");
    }

    @Test
    void deductRejectsForgedApprovalNo() {
        when(depositMapper.selectOne(any())).thenReturn(deposit(1000, 300, 0, 0, 700));
        Mockito.doThrow(new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "审批单无效或未通过"))
                .when(approvalApi).assertApproved(null, "REF1", "AP-FAKE");

        assertThatThrownBy(() -> service.deduct("T1", "SP1", 100, "REF1", "AP-FAKE", "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
        // 校验失败发生在写台账之前，保证金分文不动
        Mockito.verify(depositMapper, Mockito.never()).update(any(), any());
        Mockito.verify(depositMapper, Mockito.never()).insert(any());
    }

    @Test
    void refundRejectsApprovalBoundToOtherBusiness() {
        when(depositMapper.selectOne(any())).thenReturn(deposit(1000, 0, 0, 300, 700));
        // 他人已通过的审批单，ref_no 绑定的是别的业务单
        Mockito.doThrow(new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "审批单无效或未通过"))
                .when(approvalApi).assertApproved(null, "REF1", "AP1");

        assertThatThrownBy(() -> service.refund("T1", "SP1", 100, "REF1", "AP1", "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
        Mockito.verify(depositMapper, Mockito.never()).update(any(), any());
        Mockito.verify(depositMapper, Mockito.never()).insert(any());
    }

    @Test
    void deductFailsClosedWhenApprovalGateNotWired() {
        service = new GuaranteeServiceImpl(depositMapper, spMapper, flowMapper, outboxMapper,
                new ObjectMapper(), tenant, platform);
        when(depositMapper.selectOne(any())).thenReturn(deposit(1000, 300, 0, 0, 700));

        assertThatThrownBy(() -> service.deduct("T1", "SP1", 100, "REF1", "AP1", "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
        Mockito.verify(depositMapper, Mockito.never()).update(any(), any());
    }

    @Test
    void deductWithoutApprovalNoCreatesApprovalBoundToRefNoAndRejects() {
        // S09 两段式：未携带审批单号 → 现场创建审批单（DRAFT，ref_no=业务单号）并拒绝执行
        when(depositMapper.selectOne(any())).thenReturn(deposit(1000, 300, 0, 0, 700));
        when(approvalApi.createApproval(any())).thenReturn("AP9");

        assertThatThrownBy(() -> service.deduct("T1", "SP1", 100, "REF1", null, "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单已创建 AP9")
                .hasMessageContaining("REF1");

        org.mockito.ArgumentCaptor<com.pay.milipay.contracts.govern.ApprovalApi.CreateCommand>
                command = org.mockito.ArgumentCaptor
                .forClass(com.pay.milipay.contracts.govern.ApprovalApi.CreateCommand.class);
        Mockito.verify(approvalApi).createApproval(command.capture());
        assertThat(command.getValue().bizType()).isEqualTo("GUARANTEE");
        assertThat(command.getValue().refNo()).isEqualTo("REF1");
        assertThat(command.getValue().tenantId()).isEqualTo("T1");
        assertThat(command.getValue().amount()).isEqualTo(100L);
        // 拒绝发生在写台账之前，保证金分文不动
        Mockito.verify(depositMapper, Mockito.never()).update(any(), any());
        Mockito.verify(depositMapper, Mockito.never()).insert(any());
    }

    @Test
    void deductRejectsWhenApprovalCreatedButNotYetApproved() {
        // S09：审批单已建但未通过（DRAFT/APPROVING）→ assertApproved 拒绝，执行同样被拒
        when(depositMapper.selectOne(any())).thenReturn(deposit(1000, 300, 0, 0, 700));
        Mockito.doThrow(new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "审批单无效或未通过"))
                .when(approvalApi).assertApproved(null, "REF1", "AP-DRAFT");

        assertThatThrownBy(() -> service.deduct("T1", "SP1", 100, "REF1", "AP-DRAFT", "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
        Mockito.verify(depositMapper, Mockito.never()).update(any(), any());
    }

    @Test
    void deductAfterApprovalExecutesAndMarksExecutedToPreventReplay() {
        // S09：批后执行 → markExecuted 置 EXECUTED；重放（同一单再次执行）被 assertApproved 拒绝
        when(depositMapper.selectOne(any())).thenReturn(deposit(1000, 300, 0, 0, 700));

        GuaranteeFlowPO flow = service.deduct("T1", "SP1", 100, "REF1", "AP1", "U1");
        assertThat(flow.bizType).isEqualTo("DEDUCT");
        Mockito.verify(approvalApi).markExecuted("AP1");

        // 防重放：EXECUTED 后再次 assertApproved 即拒绝（第二次扣减分文不动）
        Mockito.doThrow(new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "审批单无效或未通过"))
                .when(approvalApi).assertApproved(null, "REF1", "AP1");
        assertThatThrownBy(() -> service.deduct("T1", "SP1", 100, "REF1", "AP1", "U1"))
                .isInstanceOf(BizException.class);
        Mockito.verify(depositMapper, Mockito.times(1)).update(any(), any());
    }

    @Test
    void deductReusesPendingApprovalInsteadOfCreatingDraft() {
        // 39 号清单遗留 5（两段式发起幂等去重）：已有未决审批单 → 复用单号提示，不再重复建 DRAFT
        when(depositMapper.selectOne(any())).thenReturn(deposit(1000, 300, 0, 0, 700));
        when(approvalApi.findPendingByRef("GUARANTEE", "REF1")).thenReturn("AP7");

        assertThatThrownBy(() -> service.deduct("T1", "SP1", 100, "REF1", null, "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未决审批单 AP7")
                .hasMessageContaining("勿重复发起");

        Mockito.verify(approvalApi, Mockito.never()).createApproval(any());
        Mockito.verify(depositMapper, Mockito.never()).update(any(), any());
        Mockito.verify(depositMapper, Mockito.never()).insert(any());
    }

    private SpDepositPO deposit(long amount, long frozen, long deducted, long refunded, long balance) {
        SpDepositPO po = new SpDepositPO();
        po.id = 1L;
        po.tenantId = "T1";
        po.spNo = "SP1";
        po.amount = amount;
        po.frozenAmount = frozen;
        po.deductedAmount = deducted;
        po.refundedAmount = refunded;
        po.balance = balance;
        po.status = "ACTIVE";
        return po;
    }
}
