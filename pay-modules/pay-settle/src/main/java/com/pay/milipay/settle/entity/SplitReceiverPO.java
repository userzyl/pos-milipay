package com.pay.milipay.settle.entity;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("split_receiver")
public class SplitReceiverPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String receiverNo; public String tenantId; public String merchantNo; public String receiverType;
 public String authStatus; public String authRef; public Integer channelCapBp; public Integer merchantCapBp;
 public Integer riskCapBp; public Integer effectiveCapBp; public String status;
}
