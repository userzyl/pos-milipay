package com.pay.milipay.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * open_api_version 持久化对象（26 T-98）：接口文档版本与变更通知，发版即登记。
 */
@TableName("open_api_version")
public class OpenApiVersionPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    public LocalDateTime createdAt;

    public LocalDateTime updatedAt;

    public String createdBy;

    public String updatedBy;

    public String traceId;

    public String verNo;

    /** TRADE / QUERY / EXT / ASSIST / BACKEND / INNER */
    public String apiGroup;

    public String version;

    public String changeNote;

    public LocalDateTime publishedAt;

    /** DRAFT / PUBLISHED / DEPRECATED */
    public String status;
}
