package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.MchChangeRepository;
import com.pay.milipay.merchant.repository.model.MchChangePO;
import com.pay.milipay.merchant.mapper.MchChangeMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MchChangeRepositoryImpl extends AbstractRepository<MchChangePO, MchChangeMapper> implements MchChangeRepository {

    public MchChangeRepositoryImpl(MchChangeMapper mapper) {
        super(mapper);
    }
}
