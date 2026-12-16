package com.pay.milipay.recon.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * §11.4 差异“已登记”自动出口（T-RECON-AUTO-REGISTER）。
 *
 * <p>与“已忽略”区分：已忽略是看过了确认无需动作；已登记是知道有这笔但暂时处理不了，
 * 属正常出口、可重新打开。只处理 24h 超期且已转人工池（{@code pool_type=TO_MANUAL}）的差异，
 * 不自动进入“已调账”（系统无权自己决定钱怎么变）。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconAutoRegisterJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(ReconAutoRegisterJobExecutor.class);

    private final ReconDiffRepository diffRepository;

    public ReconAutoRegisterJobExecutor(ReconDiffRepository diffRepository) {
        this.diffRepository = diffRepository;
    }

    @Override
    public String jobCode() {
        return "T-RECON-AUTO-REGISTER";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<ReconDiffPO> expired = diffRepository.selectList(new Query<ReconDiffPO>()
                .eq("status", "OPEN")
                .eq("pool_type", "TO_MANUAL")
                .lt("deadline_at", LocalDateTime.now())
                .orderByAsc("id")
                .last("LIMIT 200"));
        int registered = 0;
        for (ReconDiffPO diff : expired) {
            diff.status = "RESOLVED";
            diff.resolution = "REGISTERED";
            diff.reasonCode = "AUTO_REGISTERED";
            diff.handledAt = LocalDateTime.now();
            diffRepository.updateById(diff);
            registered++;
        }
        log.info("recon auto register done due={} registered={}", expired.size(), registered);
        return new Result(true, registered, 0, "REGISTERED=" + registered);
    }
}
