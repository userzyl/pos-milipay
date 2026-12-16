package com.pay.milipay.settle.repository.impl;

import com.pay.milipay.settle.mapper.PayoutReceiptMapper;
import com.pay.milipay.settle.repository.PayoutReceiptRepository;
import com.pay.milipay.settle.repository.model.PayoutReceiptPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class PayoutReceiptRepositoryImpl
        extends AbstractRepository<PayoutReceiptPO, PayoutReceiptMapper>
        implements PayoutReceiptRepository {

    private final PayoutReceiptMapper mapper;

    public PayoutReceiptRepositoryImpl(PayoutReceiptMapper mapper) {
        super(mapper);
        this.mapper = mapper;
    }

    @Override
    public PayoutReceiptPO selectByPayoutNo(String tenantId, String payoutNo) {
        return mapper.selectByPayoutNo(tenantId, payoutNo);
    }
}
