package com.pay.milipay.settle.service;

import com.pay.milipay.settle.*;
import com.pay.milipay.settle.service.*;
import com.pay.milipay.settle.repository.*;
import com.pay.milipay.settle.repository.model.*;

import com.pay.milipay.settle.service.impl.ProfitServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.repository.model.ProfitBillPO;
import com.pay.milipay.settle.repository.model.ProfitOrderPO;
import com.pay.milipay.settle.repository.ProfitBillRepository;
import com.pay.milipay.settle.repository.ProfitOrderRepository;
import com.pay.milipay.settle.service.ProfitService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProfitServiceTest {

    @Mock private ProfitOrderRepository orderMapper;
    @Mock private ProfitBillRepository billMapper;

    private ProfitService service() {
        org.springframework.transaction.support.TransactionTemplate template =
                org.mockito.Mockito.mock(org.springframework.transaction.support.TransactionTemplate.class);
        org.mockito.Mockito.doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> c =
                    inv.getArgument(0);
            c.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        return new ProfitServiceImpl(orderMapper, billMapper, template);
    }

    @Test
    void profit_amount_rounds_half_up() {
        ProfitOrderPO po = service().calculate("T1", "202612", "SP1", 1, 1000, 333, "R1");
        assertThat(po.amount).isEqualTo(33);
        verify(orderMapper).insert(any(ProfitOrderPO.class));
    }

    @Test
    void chain_validates_three_levels_and_entitlement() {
        List<ProfitOrderPO> orders = service().calculateChain("T1", "202612", "SP1",
                List.of(new ProfitService.ChainShare(1, 3000, 1000),
                        new ProfitService.ChainShare(2, 2000, 500),
                        new ProfitService.ChainShare(3, 1000, 200)),
                1000, "R1");
        assertThat(orders).hasSize(3);
        assertThat(orders).extracting(o -> o.amount).containsExactly(300L, 100L, 20L);
        verify(orderMapper, org.mockito.Mockito.times(3)).insert(any(ProfitOrderPO.class));
    }

    @Test
    void chain_allows_equal_rate() {
        // §5.7.4 / DEV-12：下级比例 ≤ 上级比例，**相等允许**；原断言把相等判成非法，与规格冲突。
        List<com.pay.milipay.settle.repository.model.ProfitOrderPO> orders =
                service().calculateChain("T1", "202612", "SP1",
                        List.of(new ProfitService.ChainShare(1, 2000, 1000),
                                new ProfitService.ChainShare(2, 2000, 500)),
                        1000, "R1");
        assertThat(orders).hasSize(2);
    }

    @Test
    void chain_rejects_inverted_rate() {
        // 倒挂（下级 > 上级）才拒绝
        assertThatThrownBy(() -> service().calculateChain("T1", "202612", "SP1",
                List.of(new ProfitService.ChainShare(1, 1000, 1000),
                        new ProfitService.ChainShare(2, 2000, 500)),
                1000, "R1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("逐级递减");
    }

    @Test
    void chain_rejects_sum_over_entitlement() {
        assertThatThrownBy(() -> service().calculateChain("T1", "202612", "SP1",
                List.of(new ProfitService.ChainShare(1, 9000, 1000),
                        new ProfitService.ChainShare(2, 8000, 1000)),
                1500, "R1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("超过服务商应得");
    }

    @Test
    void negative_base_is_offset_profit() {
        ProfitOrderPO po = service().calculate("T1", "202612", "SP1", 1, -1000, 3000, "R1");
        assertThat(po.amount).isEqualTo(-300L);
    }

    @Test
    void unconfirmed_profit_cannot_be_paid() {
        ProfitOrderPO po = new ProfitOrderPO();
        po.profitNo = "PF1";
        po.status = "CALCULATED";
        when(orderMapper.selectOne(any())).thenReturn(po);
        assertThatThrownBy(() -> service().createBill("T1", "PF1", "BANK"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void confirmed_profit_creates_pending_bill() {
        ProfitOrderPO po = new ProfitOrderPO();
        po.profitNo = "PF1";
        po.status = "CONFIRMED";
        po.amount = 100L;
        when(orderMapper.selectOne(any())).thenReturn(po);
        ProfitBillPO bill = service().createBill("T1", "PF1", "BANK");
        assertThat(bill.status).isEqualTo("PENDING");
        verify(billMapper).insert(any(ProfitBillPO.class));
    }

    @Test
    void blankChannelDefaultsToBank() {
        ProfitOrderPO po = new ProfitOrderPO();
        po.profitNo = "PF1";
        po.status = "CONFIRMED";
        po.amount = 100L;
        when(orderMapper.selectOne(any())).thenReturn(po);

        assertThat(service().createBill("T1", "PF1", null).payChannel).isEqualTo("BANK");
    }

    @Test
    void balanceChannelIsRejected() {
        ProfitOrderPO po = new ProfitOrderPO();
        po.profitNo = "PF1";
        po.status = "CONFIRMED";
        po.amount = 100L;
        when(orderMapper.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service().createBill("T1", "PF1", "BALANCE"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不得转余额");
    }

    @Test
    void legacyBalanceReassignRequiresConfirmation() {
        // 未装配双人确认 → 拒绝，不能单人改派
        assertThatThrownBy(() -> service().reassignLegacyBalance("T1", "PB1", "BANK", 1L, "U1"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void legacyReassignWithoutApprovalCreatesApprovalBoundToBillAndRejects() {
        // S09 两段式：契约装配后未携带审批单号 → 创建审批单（ref_no=账单号）并拒绝执行
        ProfitServiceImpl svc = (ProfitServiceImpl) service();
        com.pay.milipay.contracts.govern.ApprovalApi approvalApi = injectApprovalApi(svc);
        when(approvalApi.createApproval(any())).thenReturn("AP7");

        assertThatThrownBy(() -> svc.reassignLegacyBalance("T1", "PB1", "BANK", 1L, "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单已创建 AP7")
                .hasMessageContaining("PB1");

        org.mockito.ArgumentCaptor<com.pay.milipay.contracts.govern.ApprovalApi.CreateCommand> command =
                org.mockito.ArgumentCaptor.forClass(com.pay.milipay.contracts.govern.ApprovalApi.CreateCommand.class);
        org.mockito.Mockito.verify(approvalApi).createApproval(command.capture());
        assertThat(command.getValue().bizType()).isEqualTo("PROFIT_BALANCE_REASSIGN");
        assertThat(command.getValue().refNo()).isEqualTo("PB1");
        org.mockito.Mockito.verify(billMapper, org.mockito.Mockito.never()).update(any(), any());
    }

    @Test
    void legacyReassignReusesPendingApprovalInsteadOfCreatingDraft() {
        // 39 号清单遗留 5：重复发起 → 复用未决审批单号提示，不再重复建 DRAFT
        ProfitServiceImpl svc = (ProfitServiceImpl) service();
        com.pay.milipay.contracts.govern.ApprovalApi approvalApi = injectApprovalApi(svc);
        when(approvalApi.findPendingByRef("PROFIT_BALANCE_REASSIGN", "PB1")).thenReturn("AP2");

        assertThatThrownBy(() -> svc.reassignLegacyBalance("T1", "PB1", "BANK", 1L, "U1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未决审批单 AP2")
                .hasMessageContaining("勿重复发起");

        org.mockito.Mockito.verify(approvalApi, org.mockito.Mockito.never()).createApproval(any());
        org.mockito.Mockito.verify(billMapper, org.mockito.Mockito.never()).update(any(), any());
    }

    @Test
    void legacyReassignAfterApprovalExecutesAndMarksExecuted() {
        // S09：双人确认 + 审批通过 → 执行 + markExecuted 防重放
        ProfitServiceImpl svc = (ProfitServiceImpl) service();
        com.pay.milipay.contracts.govern.ApprovalApi approvalApi = injectApprovalApi(svc);
        injectDualConfirmation(svc);

        ProfitBillPO bill = new ProfitBillPO();
        bill.id = 1L;
        bill.tenantId = "T1";
        bill.billNo = "PB1";
        bill.payChannel = "BALANCE";
        when(billMapper.selectOne(any())).thenReturn(bill);

        ProfitBillPO result = svc.reassignLegacyBalance("T1", "PB1", "BANK", 1L, "U1", "AP1");

        assertThat(result.payChannel).isEqualTo("BANK");
        org.mockito.Mockito.verify(approvalApi)
                .assertApproved("PROFIT_BALANCE_REASSIGN", "PB1", "AP1");
        org.mockito.Mockito.verify(approvalApi).markExecuted("AP1");
        org.mockito.Mockito.verify(billMapper).update(any(), any());
    }

    @Test
    void legacyVoidAfterApprovalExecutesAndMarksExecuted() {
        ProfitServiceImpl svc = (ProfitServiceImpl) service();
        com.pay.milipay.contracts.govern.ApprovalApi approvalApi = injectApprovalApi(svc);
        injectDualConfirmation(svc);

        ProfitBillPO bill = new ProfitBillPO();
        bill.id = 1L;
        bill.tenantId = "T1";
        bill.billNo = "PB1";
        bill.payChannel = "BALANCE";
        when(billMapper.selectOne(any())).thenReturn(bill);

        ProfitBillPO result = svc.voidLegacyBalance("T1", "PB1", 1L, "U1", "AP1");

        assertThat(result.status).isEqualTo("FAILED");
        org.mockito.Mockito.verify(approvalApi)
                .assertApproved("PROFIT_BALANCE_VOID", "PB1", "AP1");
        org.mockito.Mockito.verify(approvalApi).markExecuted("AP1");
    }

    @SuppressWarnings("unchecked")
    private com.pay.milipay.contracts.govern.ApprovalApi injectApprovalApi(
            ProfitServiceImpl svc) {
        com.pay.milipay.contracts.govern.ApprovalApi approvalApi =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.govern.ApprovalApi.class);
        org.springframework.beans.factory.ObjectProvider<
                com.pay.milipay.contracts.govern.ApprovalApi> provider =
                org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(approvalApi);
        org.springframework.test.util.ReflectionTestUtils.setField(svc, "approvalApiProvider",
                provider);
        return approvalApi;
    }

    @SuppressWarnings("unchecked")
    private void injectDualConfirmation(ProfitServiceImpl svc) {
        com.pay.milipay.contracts.govern.DualConfirmationApi dual =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.govern.DualConfirmationApi.class);
        org.springframework.beans.factory.ObjectProvider<
                com.pay.milipay.contracts.govern.DualConfirmationApi> provider =
                org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(dual);
        org.springframework.test.util.ReflectionTestUtils.setField(svc, "dualConfirmationProvider",
                provider);
    }

    @Test
    void list_rejects_blank_tenant_and_listAll_is_platform_only() {
        assertThatThrownBy(() -> service().list(null))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
        when(orderMapper.selectList(any())).thenReturn(List.of());
        assertThat(service().listAll()).isEmpty();
    }

    @Test
    void summaryBySpExcludesPaidAndScopesTenantSp() {
        ProfitOrderPO confirmed = new ProfitOrderPO();
        confirmed.tenantId = "T1";
        confirmed.spNo = "SP1";
        confirmed.status = "CONFIRMED";
        confirmed.amount = 1000L;
        ProfitOrderPO paid = new ProfitOrderPO();
        paid.tenantId = "T1";
        paid.spNo = "SP1";
        paid.status = "PAID";
        paid.amount = 5000L;
        when(orderMapper.selectList(any())).thenReturn(List.of(confirmed, paid));

        ProfitService.ProfitSummary summary = service().summaryBySp("T1", "SP1");

        assertThat(summary.pendingAmountFen()).isEqualTo(1000L);
        assertThat(summary.pendingCount()).isEqualTo(1);
        org.mockito.ArgumentCaptor<com.pay.milipay.settle.repository.Query> captor =
                org.mockito.ArgumentCaptor.forClass(com.pay.milipay.settle.repository.Query.class);
        verify(orderMapper).selectList(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("tenant_id", "sp_no");
        assertThat(captor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("T1", "SP1");

        assertThatThrownBy(() -> service().summaryBySp(" ", "SP1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
        assertThatThrownBy(() -> service().summaryBySp("T1", " "))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
    }
}
