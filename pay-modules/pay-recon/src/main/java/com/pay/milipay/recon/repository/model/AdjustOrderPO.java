package com.pay.milipay.recon.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("adjust_order")
public class AdjustOrderPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String adjustNo; public String tenantId; public String bizType; public String refNo; public String direction;
 public Long amount; public String reasonCode; public String status; public String reviewer1; public String reviewer2;
 public LocalDateTime executedAt; public String voucherNo;
}
