package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.mapper.MerchantOutboxMessageMapper;
import com.pay.milipay.merchant.repository.MerchantOutboxMessageRepository;
import com.pay.milipay.merchant.repository.model.MerchantOutboxMessagePO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantOutboxMessageRepositoryImpl
        extends AbstractRepository<MerchantOutboxMessagePO, MerchantOutboxMessageMapper>
        implements MerchantOutboxMessageRepository {

    public MerchantOutboxMessageRepositoryImpl(MerchantOutboxMessageMapper mapper) {
        super(mapper);
    }
}
