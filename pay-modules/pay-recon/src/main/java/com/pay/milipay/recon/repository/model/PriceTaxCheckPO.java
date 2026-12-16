package com.pay.milipay.recon.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("price_tax_check")
public class PriceTaxCheckPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String checkNo; public String tenantId; public String period; public String bizType; public String billNo;
 public Long expectedTax; public Long actualTax; public Long delta; public String result; public Integer handled; public String handledBy;
}
