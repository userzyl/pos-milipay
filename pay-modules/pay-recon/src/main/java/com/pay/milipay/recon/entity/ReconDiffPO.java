package com.pay.milipay.recon.entity;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("recon_diff")
public class ReconDiffPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String diffNo; public String tenantId; public String batchNo; public Integer roundNo; public String diffType;
 public String payNo; public String channelTradeNo; public Long platformAmount; public Long channelAmount; public Long delta;
 public String owner; public LocalDateTime deadlineAt; public String action; public String reasonCode;
 public String poolType; public String status; public String resolution; public String evidenceRef; public String handler;
 public LocalDateTime closedAt;
}
