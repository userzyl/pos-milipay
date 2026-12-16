package com.pay.milipay.merchant.service;

import com.pay.milipay.contracts.notify.WebhookEndpointApi;
import java.util.List;

public interface WebhookEndpointService extends WebhookEndpointApi {

    public List<Endpoint> active(String tenantId, String appId, String eventType);
    public List<Endpoint> activeForTenant(String tenantId, String eventType);
    public void setStatus(String tenantId, String endpointNo, String status);
    public void recordDelivery(Delivery d);
}
