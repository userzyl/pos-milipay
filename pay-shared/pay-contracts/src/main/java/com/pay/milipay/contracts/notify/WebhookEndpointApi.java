package com.pay.milipay.contracts.notify;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 商户 Webhook 端点与投递记录契约（P2-09）。notify 不直连 merchant 表。
 */
public interface WebhookEndpointApi {

    String CONTRACT_VERSION = "v1";

    record Endpoint(String endpointNo, String tenantId, String appId, String url,
                    Set<String> eventTypes, String status) {
    }

    record Delivery(String deliveryNo, String endpointNo, String tenantId, String eventType,
                    String refNo, int attempt, String status, LocalDateTime nextAt,
                    Integer httpStatus, Integer costMs, String failReason) {
    }

    /** 订阅了该事件且启用的端点（按应用）。 */
    List<Endpoint> active(String tenantId, String appId, String eventType);

    /** 同一租户下订阅该事件的所有启用端点（平台事件按应用分发时用）。 */
    List<Endpoint> activeForTenant(String tenantId, String eventType);

    /** 追加一条投递明细（每次尝试一行）。 */
    void recordDelivery(Delivery delivery);

    /** 启用/停用端点（退订与恢复）。 */
    void setStatus(String tenantId, String endpointNo, String status);
}
