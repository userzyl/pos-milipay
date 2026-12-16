package com.pay.milipay.recon.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * S08 / T-13：比对完整性核查（渠道 × 业务日期必须有批次）。
 *
 * <p>比对本身由 T-11 在同一次执行内完成（拉取→解析→比对共用同一份账单内容，
 * 避免"先落文件、后无内容可比"的裂缝）；本执行器只做收口核查：昨日每个开启对账的
 * 渠道都必须存在批次，缺一个即计失败，防止"某渠道整天没跑对账"无人发现。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconCompareJobExecutor implements JobExecutor {

    private final ReconBatchRepository batchRepository;
    private final List<String> channels;

    public ReconCompareJobExecutor(ReconBatchRepository batchRepository,
                                   @org.springframework.beans.factory.annotation.Value(
                                           "${pay.recon.bill-channels:WXPAY,ALIPAY}") String billChannels) {
        this.batchRepository = batchRepository;
        List<String> list = new ArrayList<>();
        for (String c : (billChannels == null ? "" : billChannels).split(",")) {
            if (!c.isBlank()) {
                list.add(c.trim().toUpperCase(java.util.Locale.ROOT));
            }
        }
        this.channels = list;
    }

    @Override
    public String jobCode() {
        return "T-13";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDate date = LocalDate.now().minusDays(1);
        int total = 0;
        int fail = 0;
        StringBuilder notes = new StringBuilder();
        for (String channel : channels) {
            List<ReconBatchPO> batches = batchRepository.selectList(new Query<ReconBatchPO>()
                    .eq("channel_code", channel).eq("settle_date", date).last("LIMIT 1"));
            total++;
            if (batches.isEmpty()) {
                fail++;
                notes.append(channel).append(":NO_BATCH;");
            }
        }
        return new Result(fail == 0, total, fail, notes.toString());
    }
}
