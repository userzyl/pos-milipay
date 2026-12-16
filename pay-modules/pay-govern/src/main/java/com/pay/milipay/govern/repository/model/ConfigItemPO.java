package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("config_item")
public class ConfigItemPO {
 @TableId(value="id",type=IdType.AUTO) public Long id;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String configNo; public String scopeType; public String scopeRef; public String configKey; public String configValue;
 public Integer hotReload; public Integer version; public String status;
}
