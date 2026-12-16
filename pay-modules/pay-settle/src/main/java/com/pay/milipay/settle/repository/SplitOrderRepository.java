package com.pay.milipay.settle.repository;

import com.pay.milipay.settle.repository.BaseRepository;
import com.pay.milipay.settle.repository.model.SplitOrderPO;


public interface SplitOrderRepository extends BaseRepository<SplitOrderPO> {

    int countPendingReverse(String tenantId);
}
