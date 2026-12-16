package com.pay.milipay.recon.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * S08 / T-16：对账批次归档核查。
 *
 * <p>批次终态为 MATCHED（完全一致）或 DIFF_PENDING（有差异待处置）；本执行器核查
 * 昨日不存在滞留 INIT 的批次——滞留说明"拉到了账单但没比对"，计失败；已终态批次
 * 仅做数量汇总（不新增归档状态值，裁决 2 口径）。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconArchiveJobExecutor implements JobExecutor {

    private final ReconBatchRepository batchRepository;

    public ReconArchiveJobExecutor(ReconBatchRepository batchRepository) {
        this.batchRepository = batchRepository;
    }

    @Override
    public String jobCode() {
        return "T-16";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDate date = LocalDate.now().minusDays(1);
        List<ReconBatchPO> batches = batchRepository.selectList(new Query<ReconBatchPO>()
                .eq("settle_date", date));
        int init = 0;
        int closed = 0;
        for (ReconBatchPO batch : batches) {
            if ("INIT".equals(batch.status)) {
                init++;
            } else {
                closed++;
            }
        }
        return new Result(init == 0, batches.size(), init,
                "CLOSED=" + closed + ";INIT=" + init);
    }
}
