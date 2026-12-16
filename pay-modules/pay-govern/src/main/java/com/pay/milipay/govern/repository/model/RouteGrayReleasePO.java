package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** route_gray_release 持久化对象（V64，§8.4 第 2344 行）。 */
@TableName("route_gray_release")
public class RouteGrayReleasePO {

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

    /** release_no */
    public String releaseNo;

    /** rule_code */
    public String ruleCode;

    /** sp_no；NULL 表示全平台 */
    public String spNo;

    /** 灰度档位基点：100/1000/5000/10000 */
    public Integer stageBp;

    /** DRAFT / RUNNING / ROLLED_BACK / COMPLETED */
    public String status;

    /** 一键回退目标 */
    public String previousReleaseNo;

    /** started_at */
    public java.time.LocalDateTime startedAt;

    /** rolled_back_at */
    public java.time.LocalDateTime rolledBackAt;

    /** rollback_reason */
    public String rollbackReason;
}
