package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.WebhookEndpointRepository;
import com.pay.milipay.merchant.repository.model.WebhookEndpointPO;
import com.pay.milipay.merchant.mapper.WebhookEndpointMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class WebhookEndpointRepositoryImpl extends AbstractRepository<WebhookEndpointPO, WebhookEndpointMapper> implements WebhookEndpointRepository {

    public WebhookEndpointRepositoryImpl(WebhookEndpointMapper mapper) {
        super(mapper);
    }
}
