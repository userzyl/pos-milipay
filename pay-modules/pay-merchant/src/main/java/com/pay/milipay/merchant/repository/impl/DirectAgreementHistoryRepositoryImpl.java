package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.mapper.DirectAgreementHistoryMapper;
import com.pay.milipay.merchant.repository.DirectAgreementHistoryRepository;
import com.pay.milipay.merchant.repository.model.DirectAgreementHistoryPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DirectAgreementHistoryRepositoryImpl
        extends AbstractRepository<DirectAgreementHistoryPO, DirectAgreementHistoryMapper>
        implements DirectAgreementHistoryRepository {

    public DirectAgreementHistoryRepositoryImpl(DirectAgreementHistoryMapper mapper) {
        super(mapper);
    }
}
