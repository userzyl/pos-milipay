package com.pay.milipay.recon.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("recon_detail")
public class ReconDetailPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String detailNo; public String batchNo; public Integer roundNo; public String tenantId;
 public String payNo; public String channelTradeNo; public String dedupKey; public Long platformAmount; public Long channelAmount;
 public Long platformFee; public Long channelFee; public String platformStatus; public String channelStatus;
 public String matchResult; public String diffType; public LocalDate settleDate;
}
