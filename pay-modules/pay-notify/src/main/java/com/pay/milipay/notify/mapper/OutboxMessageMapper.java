package com.pay.milipay.notify.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.notify.repository.model.OutboxMessagePO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** Outbox Mapper（平台库）。 */
@Mapper
public interface OutboxMessageMapper extends BaseMapper<OutboxMessagePO> {

    /** T-24/T-25/T-26/T-27：到期待投递消息，可按聚合类型过滤/排除短信邮件推送。 */
    List<OutboxMessagePO> selectDueForDispatch(@Param("aggregateType") String aggregateType,
                                               @Param("excludeChannelTypes") boolean excludeChannelTypes,
                                               @Param("now") LocalDateTime now,
                                               @Param("limit") int limit);

    /** 投递成功：置 PUBLISHED 并写 published_at。 */
    int markPublished(@Param("id") Long id, @Param("publishedAt") LocalDateTime publishedAt);

    /** 投递失败：累计 retry_count、写 next_retry_at 与失败原因。 */
    int markFailed(@Param("id") Long id,
                   @Param("retryCount") int retryCount,
                   @Param("nextRetryAt") LocalDateTime nextRetryAt,
                   @Param("lastError") String lastError);

    /** 死信：不再重试，保留记录供人工重投。 */
    int markDead(@Param("id") Long id, @Param("lastError") String lastError);

    /** 通道未配置时，统计仍在待发/失败队列的该通道消息数。 */
    long countChannelBacklog(@Param("aggregateType") String aggregateType);

    /** T-27：按状态统计积压（PENDING/FAILED 且已到期）。 */
    long countDueBacklog(@Param("before") LocalDateTime before);

    /** T-27：死信数量（DEAD 不再自动重试）。 */
    long countDead();
}
