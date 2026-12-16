package com.pay.milipay.recon.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.DualConfirmationApi;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconDetailRepository;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.ReconSummaryRepository;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import com.pay.milipay.recon.service.impl.ReconServiceImpl;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F01：≥1000 元差异处置的全部五个动作都需要"另一登录会话确认"；
 * 金额只认差异单差额，不接受请求体金额。
 */
class ReconDualReviewAllActionsTest {

    private ReconDiffRepository diffMapper;
    private DualConfirmationApi dual;
    private ReconService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> consumer =
                    inv.getArgument(0);
            consumer.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        diffMapper = mock(ReconDiffRepository.class);
        dual = mock(DualConfirmationApi.class);
        org.springframework.beans.factory.ObjectProvider<DualConfirmationApi> dualProvider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(dualProvider.getIfAvailable()).thenReturn(dual);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.config.PlatformConfigApi> config =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(config.getIfAvailable()).thenReturn(null);
        service = new ReconServiceImpl(mock(ReconBatchRepository.class),
                mock(ReconDetailRepository.class), mock(ReconSummaryRepository.class),
                diffMapper, template, config, dualProvider);
        // 未带确认单时，真实服务抛 DUAL_CONFIRM_REQUIRED
        doThrow(new BizException(CommonErrorCode.DUAL_CONFIRM_REQUIRED, "需要双人确认"))
                .when(dual).assertConfirmed(any(), any(), isNull(), any());
    }

    private ReconDiffPO diff(long platformAmount, long channelAmount) {
        ReconDiffPO diff = new ReconDiffPO();
        diff.diffNo = "D1";
        diff.tenantId = "T1";
        diff.status = "OPEN";
        diff.platformAmount = platformAmount;
        diff.channelAmount = channelAmount;
        diff.delta = platformAmount - channelAmount;
        return diff;
    }

    private void assertRequiresConfirmation(String action) {
        when(diffMapper.selectOne(any())).thenReturn(diff(220_000L, 100_000L));
        ReconService.HandleCommand command = switch (action) {
            case "HOLD" -> new ReconService.HandleCommand("D1", action, "BANK_MISS", null, "U1",
                    null, LocalDateTime.now().plusHours(2), null, null, null, null);
            case "TRANSFER_MANUAL" -> new ReconService.HandleCommand("D1", action, "BANK_MISS",
                    null, "U1", null, null, null, null, "TK1", "U2");
            default -> new ReconService.HandleCommand("D1", action, "BANK_MISS", "EV1", "U1", null);
        };
        assertThatThrownBy(() -> service.handle(command))
                .isInstanceOf(BizException.class);
        verify(dual).assertConfirmed(any(), any(), isNull(), any());
    }

    @Test
    void ignoreWithAmountDiffIsForbiddenEvenAboveThreshold() {
        // S08/§11.3：涉及金额的差异禁止 IGNORE（抹掉一笔钱必须补单/销账/转人工）
        when(diffMapper.selectOne(any())).thenReturn(diff(220_000L, 100_000L));
        assertThatThrownBy(() -> service.handle(new ReconService.HandleCommand(
                "D1", "IGNORE", "BANK_MISS", null, "U1", null,
                null, null, "ALREADY_IGNORED", null, null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("涉及金额");
    }

    @Test
    void holdAboveThresholdRequiresSecondConfirmation() {
        assertRequiresConfirmation("HOLD");
    }

    @Test
    void transferManualAboveThresholdRequiresSecondConfirmation() {
        assertRequiresConfirmation("TRANSFER_MANUAL");
    }

    @Test
    void smallAmountZeroDeltaCanBeIgnoredByOnePerson() {
        // 零差额差异（如费用差异已对平）IGNORE 不触发双人；涉及金额的 IGNORE 已被禁止
        ReconDiffPO small = diff(1_000L, 1_000L);
        when(diffMapper.selectOne(any())).thenReturn(small);

        service.handle(new ReconService.HandleCommand(
                "D1", "IGNORE", "BANK_MISS", null, "U1", null,
                null, null, "ALREADY_IGNORED", null, null));

        verify(dual, never()).assertConfirmed(any(), any(), any(), any());
    }

    @Test
    void approvedConfirmationAllowsHandling() {
        when(diffMapper.selectOne(any())).thenReturn(diff(220_000L, 100_000L));

        service.handle(new ReconService.HandleCommand(
                "D1", "HOLD", "BANK_MISS", null, "U1", 9L,
                LocalDateTime.now().plusHours(2), null, null, null, null));

        verify(dual).assertConfirmed("RECON_DIFF_HANDLE", "D1", 9L, "U1");
    }
}
