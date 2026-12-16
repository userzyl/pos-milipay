package com.pay.milipay.settle.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("invoice")
public class InvoicePO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String invoiceNo; public String tenantId; public String invoiceType; public String originInvoiceNo; public String scope; public String period; public String requestNo;
 public Long amount; public Integer taxRateBp; public Long taxAmount; public String buyerName; public String status;
 public LocalDateTime requestedAt; public LocalDateTime issuedAt; public LocalDateTime deliveredAt; public String fileRef;
 /** §11.5 审核/作废状态机：审核通过人/时间/意见、作废时间与原因。 */
 public LocalDateTime approvedAt; public String approvedBy; public String reviewRemark;
 public LocalDateTime voidedAt; public String voidReason;
}
