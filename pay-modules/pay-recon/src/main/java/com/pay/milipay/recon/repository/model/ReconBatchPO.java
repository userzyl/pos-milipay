package com.pay.milipay.recon.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("recon_batch")
public class ReconBatchPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String batchNo; public String channelCode; public LocalDate settleDate; public Integer roundNo;
 public String fileRef; public Integer fileRows; public Long fileAmount; public Integer platformCnt; public Long platformAmount;
 public Integer matchedCnt; public Integer diffCnt; public Integer platformOnlyCnt; public Integer channelOnlyCnt;
 public String status; public LocalDateTime startedAt; public LocalDateTime finishedAt; public String operator;
}
