package com.pay.milipay.recon.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("recon_file")
public class ReconFilePO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String fileNo; public String channelCode; public LocalDate settleDate; public String fileName;
 public String fileHash; public Integer fileRows; public Long fileAmount; public String sourceUrl;
 public LocalDateTime fetchAt; public String status; public String errorMsg;
}
