package com.pay.milipay.settle.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("profit_bill")
public class ProfitBillPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String billNo; public String profitNo; public String tenantId; public Long amount; public String payChannel;
 public String status; public LocalDateTime paidAt; public String failReason; public String voucherNo;
}
