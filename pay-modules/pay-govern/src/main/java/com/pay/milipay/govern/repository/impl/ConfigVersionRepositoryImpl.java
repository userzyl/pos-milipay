package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.ConfigVersionRepository;
import com.pay.milipay.govern.repository.model.ConfigVersionPO;
import com.pay.milipay.govern.mapper.ConfigVersionMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ConfigVersionRepositoryImpl extends AbstractRepository<ConfigVersionPO, ConfigVersionMapper> implements ConfigVersionRepository {

    public ConfigVersionRepositoryImpl(ConfigVersionMapper mapper) {
        super(mapper);
    }
}
