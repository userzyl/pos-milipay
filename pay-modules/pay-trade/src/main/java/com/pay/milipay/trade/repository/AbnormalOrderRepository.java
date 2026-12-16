package com.pay.milipay.trade.repository;

import com.pay.milipay.trade.repository.BaseRepository;
import com.pay.milipay.trade.repository.model.AbnormalOrderPO;

public interface AbnormalOrderRepository extends BaseRepository<AbnormalOrderPO> {

    AbnormalOrderPO selectPendingRefund(String tenantId, String payNo);
}
