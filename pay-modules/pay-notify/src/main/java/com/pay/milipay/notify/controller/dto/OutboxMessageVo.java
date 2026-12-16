package com.pay.milipay.notify.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.notify.repository.model.OutboxMessagePO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.time.LocalDateTime;

/** OutboxMessagePO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 OutboxMessagePO。 */
@Schema(name = "OutboxMessagePO")
public class OutboxMessageVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String messageNo;
    public String tenantId;
    public String aggregateType;
    public String aggregateId;
    public String eventType;
    public String payloadJson;
    public String status;
    public Integer retryCount;
    public LocalDateTime nextRetryAt;
    public LocalDateTime publishedAt;
    public String lastError;

    public static OutboxMessageVo of(OutboxMessagePO src) {
        if (src == null) {
            return null;
        }
        OutboxMessageVo v = new OutboxMessageVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.messageNo = src.messageNo;
        v.tenantId = src.tenantId;
        v.aggregateType = src.aggregateType;
        v.aggregateId = src.aggregateId;
        v.eventType = src.eventType;
        v.payloadJson = src.payloadJson;
        v.status = src.status;
        v.retryCount = src.retryCount;
        v.nextRetryAt = src.nextRetryAt;
        v.publishedAt = src.publishedAt;
        v.lastError = src.lastError;
        return v;
    }

    public static List<OutboxMessageVo> ofList(List<OutboxMessagePO> src) {
        return src == null ? List.of() : src.stream().map(OutboxMessageVo::of).toList();
    }

    public static PageResult<OutboxMessageVo> ofPage(PageResult<OutboxMessagePO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
