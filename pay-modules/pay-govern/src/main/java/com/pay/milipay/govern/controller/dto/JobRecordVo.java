package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.JobRecordPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** JobRecordPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 JobRecordPO。 */
@Schema(name = "JobRecordPO")
public class JobRecordVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String jobNo;
    public String jobCode;
    public Integer shardNo;
    public LocalDateTime plannedAt;
    public LocalDateTime startedAt;
    public LocalDateTime finishedAt;
    public Integer totalCnt;
    public Integer failCnt;
    public Integer costMs;
    public String status;
    public String rerunOf;
    public String operator;
    public String triggerType;
    public String failReason;
    public Integer rerunCount;

    public static JobRecordVo of(JobRecordPO src) {
        if (src == null) {
            return null;
        }
        JobRecordVo v = new JobRecordVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.jobNo = src.jobNo;
        v.jobCode = src.jobCode;
        v.shardNo = src.shardNo;
        v.plannedAt = src.plannedAt;
        v.startedAt = src.startedAt;
        v.finishedAt = src.finishedAt;
        v.totalCnt = src.totalCnt;
        v.failCnt = src.failCnt;
        v.costMs = src.costMs;
        v.status = src.status;
        v.rerunOf = src.rerunOf;
        v.operator = src.operator;
        v.triggerType = src.triggerType;
        v.failReason = src.failReason;
        v.rerunCount = src.rerunCount;
        return v;
    }

    public static List<JobRecordVo> ofList(List<JobRecordPO> src) {
        return src == null ? List.of() : src.stream().map(JobRecordVo::of).toList();
    }

    public static PageResult<JobRecordVo> ofPage(PageResult<JobRecordPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
