package com.pay.milipay.contracts.notify;

/**
 * 通知投递契约。只出不进：调用方发事件即返回，任何模块不得同步依赖通知成功。
 */
public interface NotifyApi {

    String CONTRACT_VERSION = "v1";

    /** 领域事件。payload_json 带 schema_version，由通知模块渲染。 */
    record NotifyEvent(String tenantId, String aggregateType, String aggregateId,
                       String eventType, String payloadJson) {
    }

    /**
     * 发布事件。同一聚合+事件类型幂等；返回消息号或 DUPLICATE。
     */
    String publish(NotifyEvent event);
}
