package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.ApprovalOrderPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** ApprovalOrderPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 ApprovalOrderPO。 */
@Schema(name = "ApprovalOrderPO")
public class ApprovalOrderVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String approvalNo;
    public String bizType;
    public String refNo;
    public String tenantId;
    public Long amount;
    public String status;
    public String submitter;
    public String title;
    public String content;
    public Integer currentNode;
    public LocalDateTime submittedAt;
    public LocalDateTime finishedAt;

    public static ApprovalOrderVo of(ApprovalOrderPO src) {
        if (src == null) {
            return null;
        }
        ApprovalOrderVo v = new ApprovalOrderVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.approvalNo = src.approvalNo;
        v.bizType = src.bizType;
        v.refNo = src.refNo;
        v.tenantId = src.tenantId;
        v.amount = src.amount;
        v.status = src.status;
        v.submitter = src.submitter;
        v.title = src.title;
        v.content = src.content;
        v.currentNode = src.currentNode;
        v.submittedAt = src.submittedAt;
        v.finishedAt = src.finishedAt;
        return v;
    }

    public static List<ApprovalOrderVo> ofList(List<ApprovalOrderPO> src) {
        return src == null ? List.of() : src.stream().map(ApprovalOrderVo::of).toList();
    }

    public static PageResult<ApprovalOrderVo> ofPage(PageResult<ApprovalOrderPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
