package com.pay.milipay.channel.repository.model;

import java.lang.Integer;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * source_scene 持久化对象（由已评审 DDL 生成）。
 * 字段与表列一一对应；金额为 long 分、费率为 int bp，禁止 double/BigDecimal 存金额。
 */
@TableName("source_scene")
public class SourceScenePO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    /** version */
    public Integer version;

    /** created_at */
    public java.time.LocalDateTime createdAt;

    /** updated_at */
    public java.time.LocalDateTime updatedAt;

    /** created_by */
    public String createdBy;

    /** updated_by */
    public String updatedBy;

    /** trace_id */
    public String traceId;

    /** source_no */
    public String sourceNo;

    /** owner_tenant_id */
    public String ownerTenantId;

    /** scene_code */
    public String sceneCode;

    /** opened */
    public Integer opened;

    /** F14：开通状态 NONE/PENDING/OPENED（以渠道回执为唯一依据） */
    public String applyStatus;

    /** receipt_no */
    public String receiptNo;

    /** opened_at */
    public java.time.LocalDateTime openedAt;

    /** expire_at */
    public java.time.LocalDateTime expireAt;
}
