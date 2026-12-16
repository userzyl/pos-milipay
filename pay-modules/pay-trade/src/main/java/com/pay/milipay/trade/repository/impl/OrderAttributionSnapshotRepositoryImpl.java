package com.pay.milipay.trade.repository.impl;

import com.pay.milipay.trade.repository.OrderAttributionSnapshotRepository;
import com.pay.milipay.trade.repository.model.OrderAttributionSnapshotPO;
import com.pay.milipay.trade.mapper.OrderAttributionSnapshotMapper;
import com.pay.milipay.trade.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class OrderAttributionSnapshotRepositoryImpl extends AbstractRepository<OrderAttributionSnapshotPO, OrderAttributionSnapshotMapper> implements OrderAttributionSnapshotRepository {

    public OrderAttributionSnapshotRepositoryImpl(OrderAttributionSnapshotMapper mapper) {
        super(mapper);
    }
}
