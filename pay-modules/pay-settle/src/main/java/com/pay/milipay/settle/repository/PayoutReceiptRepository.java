package com.pay.milipay.settle.repository;

import com.pay.milipay.settle.repository.model.PayoutReceiptPO;

public interface PayoutReceiptRepository extends BaseRepository<PayoutReceiptPO> {

    PayoutReceiptPO selectByPayoutNo(String tenantId, String payoutNo);
}
