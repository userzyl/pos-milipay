package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** agent_relation 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("agent_relation")
public class AgentRelationPO {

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

    /** relation_no */
    public String relationNo;

    /** tenant_id */
    public String tenantId;

    /** sp_no */
    public String spNo;

    /** parent_no */
    public String parentNo;

    /** child_no */
    public String childNo;

    /** level */
    public Integer level;

    /** path */
    public String path;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** status */
    public String status;
}
