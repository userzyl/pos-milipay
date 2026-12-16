package com.pay.milipay.recon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.recon.repository.ReconDisputeCaseRepository;
import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.repository.model.ReconDisputeCasePO;
import com.pay.milipay.recon.service.impl.DisputeServiceImpl;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

/** S08 争议案件：建案→冻结→举证→裁定（先冻、后证、再定）。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DisputeServiceTest {

    @Mock private ReconDisputeCaseRepository repository;
    @Mock private AdjustService adjustService;

    private com.pay.milipay.contracts.settle.AccountFreezeApi freezeApi;
    private com.pay.milipay.contracts.trade.TradeQueryApi tradeQueryApi;
    private DisputeServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        freezeApi = mock(com.pay.milipay.contracts.settle.AccountFreezeApi.class);
        tradeQueryApi = mock(com.pay.milipay.contracts.trade.TradeQueryApi.class);
        when(tradeQueryApi.find(any(), any())).thenReturn(Optional.of(
                new com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot(
                        "P1", "T1", "M1", "WXPAY", 1000L, 1000L, "SUCCESS")));
        ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi> freezeProvider =
                mock(ObjectProvider.class);
        when(freezeProvider.getIfAvailable()).thenReturn(freezeApi);
        ObjectProvider<com.pay.milipay.contracts.trade.TradeQueryApi> tradeProvider =
                mock(ObjectProvider.class);
        when(tradeProvider.getIfAvailable()).thenReturn(tradeQueryApi);
        service = new DisputeServiceImpl(repository, adjustService);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "freezeApiProvider", freezeProvider);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "tradeQueryApiProvider", tradeProvider);
        doAnswer(inv -> {
            ReconDisputeCasePO po = inv.getArgument(0);
            po.id = 1L;
            return 1;
        }).when(repository).insert(any());
    }

    @Test
    void createRejectsDuplicateOpenCaseOnSamePayNo() {
        when(repository.selectOne(any())).thenReturn(casePo("DC1", "OPEN"));
        assertThatThrownBy(() -> service.create(new DisputeService.CreateCommand(
                "T1", "COMPLAINT", "P1", null, "U1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未结争议");
    }

    @Test
    void createRejectsUnknownCaseType() {
        assertThatThrownBy(() -> service.create(new DisputeService.CreateCommand(
                "T1", "OTHER", "P1", null, "U1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("案件类型");
    }

    @Test
    void freezeIsIdempotentAndUsesCaseRefNo() {
        ReconDisputeCasePO po = casePo("DC1", "OPEN");
        when(repository.selectOne(any())).thenReturn(po);

        service.freeze(new DisputeService.FreezeCommand("T1", "DC1", null, 500L, "U1"));

        verify(freezeApi).freeze("T1", "M1", 500L, "DP-FZ:DC1");
        assertThat(po.frozenAmount).isEqualTo(500L);
        assertThat(po.status).isEqualTo("HANDLING");

        service.freeze(new DisputeService.FreezeCommand("T1", "DC1", null, 500L, "U1"));
        verify(freezeApi, org.mockito.Mockito.times(1)).freeze(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
    }

    @Test
    void evidenceRequiresRefAndRecordsFirstResponse() {
        ReconDisputeCasePO po = casePo("DC1", "OPEN");
        when(repository.selectOne(any())).thenReturn(po);

        service.evidence(new DisputeService.EvidenceCommand("T1", "DC1", "EV1", "U1"));

        assertThat(po.evidenceRef).isEqualTo("EV1");
        assertThat(po.firstRespAt).isNotNull();
        assertThat(po.status).isEqualTo("HANDLING");
    }

    @Test
    void adjudicateWinReleasesFrozenAmount() {
        ReconDisputeCasePO po = casePo("DC1", "HANDLING");
        po.frozenAmount = 500L;
        when(repository.selectOne(any())).thenReturn(po);

        service.adjudicate(new DisputeService.AdjudicateCommand("T1", "DC1", true, "证据充分", "U1"));

        verify(freezeApi).release("T1", "M1", 500L, "DP-RL:DC1");
        assertThat(po.releasedAmount).isEqualTo(500L);
        assertThat(po.deductedAmount).isEqualTo(0L);
        assertThat(po.status).isEqualTo("CLOSED");
    }

    @Test
    void adjudicateLoseCreatesAdjustOrderInsteadOfDirectDeduction() {
        ReconDisputeCasePO po = casePo("DC1", "HANDLING");
        po.frozenAmount = 500L;
        when(repository.selectOne(any())).thenReturn(po);

        service.adjudicate(new DisputeService.AdjudicateCommand("T1", "DC1", false, "证据不足", "U1"));

        verify(adjustService).create(eq("T1"), eq("DISPUTE"), eq("DC1"), eq("OUT"), eq(500L),
                eq("DISPUTE_LOST"), eq("U1"));
        verify(freezeApi, never()).release(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
        assertThat(po.deductedAmount).isEqualTo(500L);
        assertThat(po.status).isEqualTo("CLOSED");
    }

    @Test
    void closedCaseCannotBeAdjudicatedAgain() {
        when(repository.selectOne(any())).thenReturn(casePo("DC1", "CLOSED"));
        assertThatThrownBy(() -> service.adjudicate(new DisputeService.AdjudicateCommand(
                "T1", "DC1", true, "x", "U1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已结案");
    }

    private static ReconDisputeCasePO casePo(String caseNo, String status) {
        ReconDisputeCasePO po = new ReconDisputeCasePO();
        po.caseNo = caseNo;
        po.tenantId = "T1";
        po.payNo = "P1";
        po.status = status;
        po.caseType = "COMPLAINT";
        return po;
    }
}
