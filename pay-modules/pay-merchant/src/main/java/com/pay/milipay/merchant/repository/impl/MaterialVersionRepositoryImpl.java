package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.MaterialVersionRepository;
import com.pay.milipay.merchant.repository.model.MaterialVersionPO;
import com.pay.milipay.merchant.mapper.MaterialVersionMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MaterialVersionRepositoryImpl extends AbstractRepository<MaterialVersionPO, MaterialVersionMapper> implements MaterialVersionRepository {

    public MaterialVersionRepositoryImpl(MaterialVersionMapper mapper) {
        super(mapper);
    }
}
