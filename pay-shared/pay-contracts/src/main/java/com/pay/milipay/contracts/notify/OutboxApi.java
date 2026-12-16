package com.pay.milipay.contracts.notify;

import java.util.List;

/**
 * 本地消息（outbox）读取契约：供账务等下游模块做“上游事务已提交”的最终一致消费。
 *
 * <p>上游在业务事务内写 outbox；下游按 eventType 拉取后由自己的幂等键落账，再 {@link #markConsumed}。
 * 不提供“重发消息”能力，投递仍由 pay-notify 负责。</p>
 */
public interface OutboxApi {

    String CONTRACT_VERSION = "v1";

    /** 待消费消息；payloadJson 为原始 JSON，由消费方按 schema_version 解析。 */
    record PendingEvent(Long id, String tenantId, String aggregateId, String payloadJson) {
    }

    /**
     * 拉取指定事件类型的未消费消息，按 id 升序。
     *
     * @param eventType 事件类型，如 PAY_SUCCESS
     * @param limit     单次上限
     */
    List<PendingEvent> pending(String eventType, int limit);

    /** 标记已消费；并发重复调用幂等（已消费则直接返回）。 */
    void markConsumed(Long id, String consumer);
}
