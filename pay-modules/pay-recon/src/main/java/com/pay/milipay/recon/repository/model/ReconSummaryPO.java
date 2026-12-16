package com.pay.milipay.recon.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("recon_summary")
public class ReconSummaryPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String summaryNo; public String batchNo; public String tenantId; public String mchNo;
 public Integer platformCnt; public Long platformAmount; public Integer channelCnt; public Long channelAmount;
 public Long delta; public Integer balanced;
}
