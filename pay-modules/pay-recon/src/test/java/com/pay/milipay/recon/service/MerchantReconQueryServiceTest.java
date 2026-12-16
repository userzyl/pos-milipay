package com.pay.milipay.recon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconDetailRepository;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.repository.model.ReconDetailPO;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** B4B-P3-3：批次 diffCount 按本租户差异计数；空 tenant 拒绝；下载只含本租户明细。 */
class MerchantReconQueryServiceTest {

    private final ReconDiffRepository diffRepository = mock(ReconDiffRepository.class);
    private final ReconBatchRepository batchRepository = mock(ReconBatchRepository.class);
    private final ReconDetailRepository detailRepository = mock(ReconDetailRepository.class);
    private final MerchantReconQueryService service =
            new MerchantReconQueryService(diffRepository, batchRepository, detailRepository);

    @Test
    void batchesRejectBlankTenantAndCountTenantDiffs() {
        assertThatThrownBy(() -> service.batches(" ")).isInstanceOf(BizException.class);

        ReconDiffPO d1 = new ReconDiffPO();
        d1.tenantId = "t1";
        d1.batchNo = "B1";
        when(diffRepository.selectList(any())).thenReturn(List.of(d1, d1));
        ReconBatchPO batch = new ReconBatchPO();
        batch.batchNo = "B1";
        batch.settleDate = LocalDate.of(2026, 12, 5);
        batch.status = "DIFF_PENDING";
        batch.diffCnt = 9; // 渠道全局值；商户视图只认本租户差异 2
        when(batchRepository.selectList(any())).thenReturn(List.of(batch));

        List<MerchantReconQueryService.BatchView> list = service.batches("t1");
        assertThat(list).hasSize(1);
        assertThat(list.get(0).diffCount()).isEqualTo(2);
    }

    @Test
    void downloadCsvOnlyIncludesTenantBatchDetails() {
        ReconDiffPO diff = new ReconDiffPO();
        diff.tenantId = "t1";
        diff.batchNo = "B1";
        when(diffRepository.selectCount(any())).thenReturn(1L);
        ReconBatchPO batch = new ReconBatchPO();
        batch.batchNo = "B1";
        batch.settleDate = LocalDate.of(2026, 12, 5);
        batch.status = "DIFF_PENDING";
        when(batchRepository.selectOne(any())).thenReturn(batch);
        ReconDetailPO detail = new ReconDetailPO();
        detail.detailNo = "D1";
        detail.payNo = "P1";
        detail.matchResult = "DIFF";
        detail.settleDate = LocalDate.of(2026, 12, 5);
        when(detailRepository.selectList(any())).thenReturn(List.of(detail));

        String csv = service.downloadCsv("t1", "B1");
        assertThat(csv).contains("detail_no,pay_no").contains("D1,P1");
    }
}
