package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.mapper.DmChannelConfigMapper;
import com.pay.milipay.merchant.repository.DmChannelConfigRepository;
import com.pay.milipay.merchant.repository.model.DmChannelConfigPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

/** dm_channel_config 仓储实现（MyBatis-Plus 委托）。 */
@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DmChannelConfigRepositoryImpl
        extends AbstractRepository<DmChannelConfigPO, DmChannelConfigMapper>
        implements DmChannelConfigRepository {

    public DmChannelConfigRepositoryImpl(DmChannelConfigMapper mapper) {
        super(mapper);
    }
}
