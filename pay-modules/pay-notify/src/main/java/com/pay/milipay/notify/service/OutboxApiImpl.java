package com.pay.milipay.notify.service;

import com.pay.milipay.contracts.notify.OutboxApi;
import com.pay.milipay.notify.repository.OutboxMessageRepository;
import com.pay.milipay.notify.repository.Query;
import com.pay.milipay.notify.repository.Update;
import com.pay.milipay.notify.repository.model.OutboxMessagePO;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * OutboxApi 实现：只暴露“读未消费事件 + 标记已消费”，不改投递状态、不重发。
 */
@Service
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class OutboxApiImpl implements OutboxApi {

    private final OutboxMessageRepository outboxRepository;

    public OutboxApiImpl(OutboxMessageRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    @Override
    public List<PendingEvent> pending(String eventType, int limit) {
        if (eventType == null || eventType.isBlank() || limit <= 0) {
            return List.of();
        }
        List<OutboxMessagePO> rows = outboxRepository.selectList(new Query<OutboxMessagePO>()
                .eq("event_type", eventType).isNull("consumed_at")
                .orderByAsc("id").last("LIMIT " + limit));
        return rows.stream()
                .map(row -> new PendingEvent(row.id, row.tenantId, row.aggregateId, row.payloadJson))
                .toList();
    }

    @Override
    public void markConsumed(Long id, String consumer) {
        if (id == null) {
            return;
        }
        // 条件更新：已消费的不覆盖，重复调用天然幂等。
        outboxRepository.update(null, new Update<OutboxMessagePO>()
                .set("consumed_at", LocalDateTime.now())
                .set("consumer", consumer)
                .eq("id", id)
                .isNull("consumed_at"));
    }
}
