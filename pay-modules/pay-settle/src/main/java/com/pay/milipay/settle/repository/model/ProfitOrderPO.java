package com.pay.milipay.settle.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("profit_order")
public class ProfitOrderPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String profitNo; public String tenantId; public String period; public String spNo; public Integer agentLevel;
 public Long baseAmount; public Integer rateBp; public Long amount; public String ruleVersion; public Integer sumCheck;
 public String status; public String confirmedBy; public LocalDateTime confirmedAt;
}
