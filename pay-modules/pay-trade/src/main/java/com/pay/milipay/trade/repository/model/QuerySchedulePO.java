package com.pay.milipay.trade.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** query_schedule（S06）：按单查单梯度计划。 */
@TableName("query_schedule")
public class QuerySchedulePO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String tenantId;
    public String payNo;
    public String sceneKind;
    public Integer attemptNo;
    public Integer stage;
    public LocalDateTime nextQueryAt;
    public Integer exhausted;
}
