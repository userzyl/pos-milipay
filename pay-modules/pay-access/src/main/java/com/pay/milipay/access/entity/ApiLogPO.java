package com.pay.milipay.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * api_log 持久化对象（26 T-97）：开放接口调用日志，不落报文正文。
 */
@TableName("api_log")
public class ApiLogPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    public Integer version;

    public LocalDateTime createdAt;

    public LocalDateTime updatedAt;

    public String createdBy;

    public String updatedBy;

    /** 链路 ID，唯一排障依据 */
    public String traceId;

    /** 日志序号（与 id 同源，保留契约字段名） */
    public Long logNo;

    public String appId;

    public String tenantId;

    /** 请求路径（/v1/*） */
    public String path;

    public String method;

    public Integer httpCode;

    /** 业务错误码 */
    public String bizCode;

    public Integer costMs;

    public String clientIp;

    public LocalDateTime requestedAt;
}
