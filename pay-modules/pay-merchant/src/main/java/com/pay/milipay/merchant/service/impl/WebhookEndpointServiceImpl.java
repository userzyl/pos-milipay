package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.Update;
import com.pay.milipay.merchant.service.*;
import com.pay.milipay.contracts.notify.WebhookEndpointApi;
import com.pay.milipay.merchant.repository.model.WebhookDeliveryPO;
import com.pay.milipay.merchant.repository.model.WebhookEndpointPO;
import com.pay.milipay.merchant.repository.WebhookDeliveryRepository;
import com.pay.milipay.merchant.repository.WebhookEndpointRepository;
import java.util.List;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Webhook 端点只读与投递记录实现（P2-09）。notify 通过契约访问，不直连商户库。
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class WebhookEndpointServiceImpl implements WebhookEndpointService, WebhookEndpointApi {

    private final WebhookEndpointRepository endpointMapper;
    private final WebhookDeliveryRepository deliveryMapper;

    public WebhookEndpointServiceImpl(WebhookEndpointRepository endpointMapper,
                                  WebhookDeliveryRepository deliveryMapper) {
        this.endpointMapper = endpointMapper;
        this.deliveryMapper = deliveryMapper;
    }

    @Override
    public List<Endpoint> active(String tenantId, String appId, String eventType) {
        return endpointMapper.selectList(new Query<WebhookEndpointPO>()
                        .eq("tenant_id", tenantId).eq("app_id", appId).eq("status", "ACTIVE"))
                .stream()
                .filter(e -> e.eventTypes == null || e.eventTypes.contains(eventType))
                .map(e -> new Endpoint(e.endpointNo, e.tenantId, e.appId, e.url, Set.of(), e.status))
                .toList();
    }

    @Override
    public List<Endpoint> activeForTenant(String tenantId, String eventType) {
        return endpointMapper.selectList(new Query<WebhookEndpointPO>()
                        .eq("tenant_id", tenantId).eq("status", "ACTIVE"))
                .stream()
                .filter(e -> e.eventTypes == null || e.eventTypes.contains(eventType))
                .map(e -> new Endpoint(e.endpointNo, e.tenantId, e.appId, e.url, Set.of(), e.status))
                .toList();
    }

    @Override
    public void setStatus(String tenantId, String endpointNo, String status) {
        endpointMapper.update(null, new com.pay.milipay.merchant.repository.Update<WebhookEndpointPO>()
                .eq("tenant_id", tenantId).eq("endpoint_no", endpointNo)
                .set("status", status));
    }

    @Override
    public void recordDelivery(Delivery d) {
        WebhookDeliveryPO po = new WebhookDeliveryPO();
        po.deliveryNo = d.deliveryNo();
        po.endpointNo = d.endpointNo();
        po.tenantId = d.tenantId();
        po.eventType = d.eventType();
        po.refNo = d.refNo();
        po.attempt = d.attempt();
        po.status = d.status();
        po.nextAt = d.nextAt();
        po.httpStatus = d.httpStatus();
        po.costMs = d.costMs();
        po.failReason = d.failReason();
        deliveryMapper.insert(po);
    }
}
