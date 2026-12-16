package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("announcement")
public class AnnouncementPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String annNo; public String scope; public String tenantId; public String title; public String contentRef;
 public LocalDateTime publishAt; public LocalDateTime expireAt; public String status;
}
