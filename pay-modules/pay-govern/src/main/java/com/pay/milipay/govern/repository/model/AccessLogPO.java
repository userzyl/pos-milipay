package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;

/** access_log（平台库，§15.6.1 登录日志基线；只读，写入方在 identity 链路）。 */
@TableName("access_log")
public class AccessLogPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public Long logNo; public String account; public String loginType; public String clientIp;
 public String userAgent; public String result; public String failReason; public LocalDateTime loginAt;
}
