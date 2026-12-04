package com.pay.milipay.trade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.trade.entity.AbnormalOrderPO;
import com.pay.milipay.trade.mapper.AbnormalOrderMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 异常单三池与 24h 终态（P2-07）：未知/待收敛进入池；到期只落 IGNORED/REGISTERED，
 * 不自动改交易为成功或失败。
 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class AbnormalPoolService {

    private final AbnormalOrderMapper mapper;

    public AbnormalPoolService(AbnormalOrderMapper mapper) {
        this.mapper = mapper;
    }

    public AbnormalOrderPO open(String payNo, String tenantId, String poolType) {
        AbnormalOrderPO existing = mapper.selectOne(new QueryWrapper<AbnormalOrderPO>()
                .eq("pay_no", payNo).eq("pool_type", poolType).last("LIMIT 1"));
        if (existing != null) {
            return existing;
        }
        AbnormalOrderPO po = new AbnormalOrderPO();
        po.payNo = payNo;
        po.tenantId = tenantId;
        po.poolType = poolType;
        po.firstSeenAt = LocalDateTime.now();
        po.deadlineAt = LocalDateTime.now().plusHours(24);
        po.queryCount = 0;
        po.status = "OPEN";
        mapper.insert(po);
        return po;
    }

    /** 24h 到期只关闭为 IGNORED/REGISTERED，不修改支付单状态。 */
    public int autoCloseExpired(LocalDateTime now) {
        List<AbnormalOrderPO> expired = mapper.selectList(new QueryWrapper<AbnormalOrderPO>()
                .eq("status", "OPEN").lt("deadline_at", now));
        for (AbnormalOrderPO po : expired) {
            po.status = "CLOSED";
            po.resolution = "IGNORED";
            po.closedAt = now;
            mapper.updateById(po);
        }
        return expired.size();
    }
}
