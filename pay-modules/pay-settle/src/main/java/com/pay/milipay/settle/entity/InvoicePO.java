package com.pay.milipay.settle.entity;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("invoice")
public class InvoicePO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String invoiceNo; public String tenantId; public String invoiceType; public String originInvoiceNo; public String scope;
 public Long amount; public Integer taxRateBp; public Long taxAmount; public String buyerName; public String status;
 public LocalDateTime requestedAt; public LocalDateTime issuedAt; public LocalDateTime deliveredAt; public String fileRef;
}
