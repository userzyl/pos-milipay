package com.pay.milipay.merchant.repository.impl;

import com.pay.milipay.merchant.repository.WebhookDeliveryRepository;
import com.pay.milipay.merchant.repository.model.WebhookDeliveryPO;
import com.pay.milipay.merchant.mapper.WebhookDeliveryMapper;
import com.pay.milipay.merchant.repository.impl.AbstractRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

@Repository
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class WebhookDeliveryRepositoryImpl extends AbstractRepository<WebhookDeliveryPO, WebhookDeliveryMapper> implements WebhookDeliveryRepository {

    public WebhookDeliveryRepositoryImpl(WebhookDeliveryMapper mapper) {
        super(mapper);
    }
}
