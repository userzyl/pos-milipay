package com.pay.milipay.recon.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconDetailRepository;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.repository.model.ReconDetailPO;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 商户端对账只读（P-MC-05）：按 tenant 的差异记录反查批次，并支持明细 CSV 下载。 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class MerchantReconQueryService {

    public record BatchView(String batchNo, LocalDate period, long diffCount, String status) {
    }

    private final ReconDiffRepository diffRepository;
    private final ReconBatchRepository batchRepository;
    private final ReconDetailRepository detailRepository;

    public MerchantReconQueryService(ReconDiffRepository diffRepository,
                                     ReconBatchRepository batchRepository,
                                     ReconDetailRepository detailRepository) {
        this.diffRepository = diffRepository;
        this.batchRepository = batchRepository;
        this.detailRepository = detailRepository;
    }

    public List<BatchView> batches(String tenantId) {
        requireTenant(tenantId);
        List<ReconDiffPO> diffs = diffRepository.selectList(new Query<ReconDiffPO>()
                .eq("tenant_id", tenantId));
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ReconDiffPO diff : diffs) {
            if (diff.batchNo != null) counts.merge(diff.batchNo, 1L, Long::sum);
        }
        if (counts.isEmpty()) return List.of();
        return batchRepository.selectList(new Query<ReconBatchPO>()
                        .in("batch_no", counts.keySet()).orderByDesc("id")).stream()
                .map(b -> new BatchView(b.batchNo, b.settleDate,
                        counts.getOrDefault(b.batchNo, 0L), b.status)).toList();
    }

    /**
     * 商户对账单下载：只导出本租户该批次明细 CSV。
     */
    public String downloadCsv(String tenantId, String batchNo) {
        requireTenant(tenantId);
        if (batchNo == null || batchNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        batch(tenantId, batchNo);
        List<ReconDetailPO> rows = detailRepository.selectList(new Query<ReconDetailPO>()
                .eq("tenant_id", tenantId).eq("batch_no", batchNo).orderByAsc("id"));
        StringBuilder csv = new StringBuilder(
                "detail_no,pay_no,platform_amount,channel_amount,match_result,diff_type,settle_date\n");
        for (ReconDetailPO r : rows) {
            csv.append(nvl(r.detailNo)).append(',').append(nvl(r.payNo)).append(',')
                    .append(r.platformAmount == null ? "" : r.platformAmount).append(',')
                    .append(r.channelAmount == null ? "" : r.channelAmount).append(',')
                    .append(nvl(r.matchResult)).append(',').append(nvl(r.diffType)).append(',')
                    .append(r.settleDate == null ? "" : r.settleDate).append('\n');
        }
        return csv.toString();
    }

    public BatchView batch(String tenantId, String batchNo) {
        requireTenant(tenantId);
        long count = diffRepository.selectCount(new Query<ReconDiffPO>()
                .eq("tenant_id", tenantId).eq("batch_no", batchNo));
        ReconBatchPO batch = batchRepository.selectOne(new Query<ReconBatchPO>()
                .eq("batch_no", batchNo).last("LIMIT 1"));
        if (batch == null || count == 0) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return new BatchView(batch.batchNo, batch.settleDate, count, batch.status);
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "缺少租户，拒绝跨租户查询");
        }
    }

    private static String nvl(String value) {
        return value == null ? "" : value.replace(",", " ");
    }
}
