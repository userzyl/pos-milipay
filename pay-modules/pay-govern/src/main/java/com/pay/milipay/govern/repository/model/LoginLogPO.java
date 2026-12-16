package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;

/** login_log（平台库，§15.6.1 登录日志；含失败原因与哈希链字段，读取方不写）。 */
@TableName("login_log")
public class LoginLogPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String userId; public String tenantId; public String entry; public String loginType;
 public String result; public String failReason; public String ip; public String userAgent; public String deviceId;
 public String prevHash; public String currHash;
}
