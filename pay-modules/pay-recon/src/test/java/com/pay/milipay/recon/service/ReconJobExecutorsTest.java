package com.pay.milipay.recon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.contracts.recon.ReconBillApi;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.ReconFileRepository;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import com.pay.milipay.recon.repository.model.ReconFilePO;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** S08：对账跑批执行器（T-11/T-12/T-13/T-14/T-16）——不伪造成功。 */
class ReconJobExecutorsTest {

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(value);
        return p;
    }

    @Test
    void t11_reconciles_when_bill_and_platform_lines_available() {
        ReconBillApi billApi = mock(ReconBillApi.class);
        when(billApi.fetchDailyBill(eq("WXPAY"), any(), anyString()))
                .thenReturn(Optional.of(new ReconBillApi.Bill("wx.csv", "P1,1000,1,SUCCESS,T1,M1")));
        TradeQueryApi tradeApi = mock(TradeQueryApi.class);
        when(tradeApi.reconLines(any(), eq("WXPAY"))).thenReturn(List.of(
                new TradeQueryApi.ReconLine("T1", "M1", "P1", "O1", "CH1", 1000L, 1L, "SUCCESS")));
        ReconFileService fileService = mock(ReconFileService.class);
        ReconFilePO file = new ReconFilePO();
        file.fileNo = "RF1";
        when(fileService.registerAndParse(anyString(), any(), anyString(), anyString()))
                .thenReturn(new ReconFileService.ParseResult(file,
                        List.of(new ReconService.Line("T1", "M1", "P1", "CH1", 1000L, 1L, "SUCCESS", "O1"))));
        ReconService reconService = mock(ReconService.class);
        ReconBatchPO batch = new ReconBatchPO();
        batch.batchNo = "RB1";
        when(reconService.start(any())).thenReturn(batch);

        ReconPullJobExecutor executor = new ReconPullJobExecutor(provider(billApi), provider(tradeApi),
                fileService, reconService);
        org.springframework.test.util.ReflectionTestUtils.setField(executor, "billChannels", "WXPAY");
        JobExecutor.Result result = executor.execute(0);

        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.fail()).isZero();
        org.mockito.Mockito.verify(reconService).reconcile(any());
    }

    @Test
    void t11_fails_when_bill_api_not_wired() {
        ReconPullJobExecutor executor = new ReconPullJobExecutor(provider(null), provider(null),
                mock(ReconFileService.class), mock(ReconService.class));
        JobExecutor.Result result = executor.execute(0);
        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("NOT_WIRED");
    }

    @Test
    void t12_fails_and_alerts_on_failed_parse() {
        ReconFileRepository repo = mock(ReconFileRepository.class);
        ReconFilePO file = new ReconFilePO();
        file.fileNo = "RF1";
        file.channelCode = "WXPAY";
        when(repo.selectList(any())).thenReturn(List.of(file));
        ReconParseCheckJobExecutor executor = new ReconParseCheckJobExecutor(repo, provider(null));
        JobExecutor.Result result = executor.execute(0);
        assertThat(result.success()).isFalse();
        assertThat(result.fail()).isEqualTo(1);
    }

    @Test
    void t13_fails_when_a_channel_has_no_batch() {
        ReconBatchRepository repo = mock(ReconBatchRepository.class);
        when(repo.selectList(any())).thenReturn(List.of());
        ReconCompareJobExecutor executor = new ReconCompareJobExecutor(repo, "WXPAY");
        JobExecutor.Result result = executor.execute(0);
        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("NO_BATCH");
    }

    @Test
    void t14_counts_open_diffs_and_stays_success() {
        ReconDiffRepository repo = mock(ReconDiffRepository.class);
        when(repo.selectList(any())).thenReturn(List.of(new ReconDiffPO()));
        ReconDiffPoolJobExecutor executor = new ReconDiffPoolJobExecutor(repo, provider(null));
        JobExecutor.Result result = executor.execute(0);
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
    }

    @Test
    void t16_detects_stuck_init_batch() {
        ReconBatchRepository repo = mock(ReconBatchRepository.class);
        ReconBatchPO init = new ReconBatchPO();
        init.status = "INIT";
        ReconBatchPO matched = new ReconBatchPO();
        matched.status = "MATCHED";
        when(repo.selectList(any())).thenReturn(List.of(init, matched));
        ReconArchiveJobExecutor executor = new ReconArchiveJobExecutor(repo);
        JobExecutor.Result result = executor.execute(0);
        assertThat(result.success()).isFalse();
        assertThat(result.fail()).isEqualTo(1);
    }
}
