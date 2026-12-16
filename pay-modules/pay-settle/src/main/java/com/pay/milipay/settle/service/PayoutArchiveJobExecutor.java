package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * §10.7 划付归档任务（T-PAYOUT-ARCHIVE）：指令、复核记录、回执、退票一并归档 5 年。
 *
 * <p>本任务只推进归档状态（PENDING → ARCHIVED），不删除任何记录；真正迁移到归档库
 * 由数据生命周期任务按 archive_due_at 执行。归档到期 = 付款成功 + 5 年。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class PayoutArchiveJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(PayoutArchiveJobExecutor.class);

    private final PayoutOrderRepository payoutRepository;

    public PayoutArchiveJobExecutor(PayoutOrderRepository payoutRepository) {
        this.payoutRepository = payoutRepository;
    }

    @Override
    public String jobCode() {
        return "T-PAYOUT-ARCHIVE";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<PayoutOrderPO> due = payoutRepository.selectList(new Query<PayoutOrderPO>()
                .eq("archive_status", "PENDING")
                .le("archive_due_at", LocalDateTime.now())
                .orderByAsc("id")
                .last("LIMIT 200"));
        int archived = 0;
        for (PayoutOrderPO po : due) {
            po.archiveStatus = "ARCHIVED";
            payoutRepository.update(po, new Update<PayoutOrderPO>()
                    .eq("id", po.id).eq("tenant_id", po.tenantId));
            archived++;
        }
        log.info("payout archive done due={} archived={}", due.size(), archived);
        return new Result(true, archived, 0, "ARCHIVED=" + archived);
    }
}
