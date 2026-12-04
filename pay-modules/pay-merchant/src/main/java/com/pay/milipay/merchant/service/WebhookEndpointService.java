package com.pay.milipay.merchant.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.contracts.notify.WebhookEndpointApi;
import com.pay.milipay.merchant.entity.WebhookDeliveryPO;
import com.pay.milipay.merchant.entity.WebhookEndpointPO;
import com.pay.milipay.merchant.mapper.WebhookDeliveryMapper;
import com.pay.milipay.merchant.mapper.WebhookEndpointMapper;
import java.util.List;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Webhook 端点只读与投递记录实现（P2-09）。notify 通过契约访问，不直连商户库。
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class WebhookEndpointService implements WebhookEndpointApi {

    private final WebhookEndpointMapper endpointMapper;
    private final WebhookDeliveryMapper deliveryMapper;

    public WebhookEndpointService(WebhookEndpointMapper endpointMapper,
                                  WebhookDeliveryMapper deliveryMapper) {
        this.endpointMapper = endpointMapper;
        this.deliveryMapper = deliveryMapper;
    }

    @Override
    public List<Endpoint> active(String tenantId, String appId, String eventType) {
        return endpointMapper.selectList(new QueryWrapper<WebhookEndpointPO>()
                        .eq("tenant_id", tenantId).eq("app_id", appId).eq("status", "ACTIVE"))
                .stream()
                .filter(e -> e.eventTypes == null || e.eventTypes.contains(eventType))
                .map(e -> new Endpoint(e.endpointNo, e.tenantId, e.appId, e.url, Set.of(), e.status))
                .toList();
    }

    @Override
    public List<Endpoint> activeForTenant(String tenantId, String eventType) {
        return endpointMapper.selectList(new QueryWrapper<WebhookEndpointPO>()
                        .eq("tenant_id", tenantId).eq("status", "ACTIVE"))
                .stream()
                .filter(e -> e.eventTypes == null || e.eventTypes.contains(eventType))
                .map(e -> new Endpoint(e.endpointNo, e.tenantId, e.appId, e.url, Set.of(), e.status))
                .toList();
    }

    @Override
    public void setStatus(String tenantId, String endpointNo, String status) {
        endpointMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<WebhookEndpointPO>()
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
