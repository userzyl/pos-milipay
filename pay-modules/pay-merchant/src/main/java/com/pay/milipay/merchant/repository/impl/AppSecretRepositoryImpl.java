package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.AppSecretRepository;
import com.pay.milipay.merchant.repository.model.AppSecretPO;
import com.pay.milipay.merchant.mapper.AppSecretMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class AppSecretRepositoryImpl extends AbstractRepository<AppSecretPO, AppSecretMapper> implements AppSecretRepository {

    public AppSecretRepositoryImpl(AppSecretMapper mapper) {
        super(mapper);
    }
}
