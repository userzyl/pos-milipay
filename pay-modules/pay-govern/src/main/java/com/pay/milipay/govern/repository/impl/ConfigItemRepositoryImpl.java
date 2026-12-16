package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.repository.ConfigItemRepository;
import com.pay.milipay.govern.repository.model.ConfigItemPO;
import com.pay.milipay.govern.mapper.ConfigItemMapper;
import com.pay.milipay.govern.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;


@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ConfigItemRepositoryImpl extends AbstractRepository<ConfigItemPO, ConfigItemMapper> implements ConfigItemRepository {

    public ConfigItemRepositoryImpl(ConfigItemMapper mapper) {
        super(mapper);
    }
}
