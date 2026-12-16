package com.pay.milipay.trade.repository.impl;

import com.pay.milipay.trade.repository.AbnormalOrderRepository;
import com.pay.milipay.trade.repository.model.AbnormalOrderPO;
import com.pay.milipay.trade.mapper.AbnormalOrderMapper;
import com.pay.milipay.trade.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class AbnormalOrderRepositoryImpl extends AbstractRepository<AbnormalOrderPO, AbnormalOrderMapper> implements AbnormalOrderRepository {

    private final AbnormalOrderMapper mapper;

    public AbnormalOrderRepositoryImpl(AbnormalOrderMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public AbnormalOrderPO selectPendingRefund(String tenantId, String payNo) {
        return mapper.selectPendingRefund(tenantId, payNo);
    }
}
