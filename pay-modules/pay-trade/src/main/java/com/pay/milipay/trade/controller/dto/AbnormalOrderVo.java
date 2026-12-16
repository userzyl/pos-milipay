package com.pay.milipay.trade.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.trade.repository.model.AbnormalOrderPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.time.LocalDateTime;

/** AbnormalOrderPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 AbnormalOrderPO。 */
@Schema(name = "AbnormalOrderPO")
public class AbnormalOrderVo {

    public Long id;
    /** §9.9.1：异常池记录号（abnormal_no）。 */
    public String abnormalNo;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String payNo;
    public String tenantId;
    public String poolType;
    public LocalDateTime firstSeenAt;
    public LocalDateTime deadlineAt;
    public Integer queryCount;
    public LocalDateTime lastQueryAt;
    public String status;
    public String handler;
    public String resolution;
    public String reasonCode;
    public LocalDateTime closedAt;

    public static AbnormalOrderVo of(AbnormalOrderPO src) {
        if (src == null) {
            return null;
        }
        AbnormalOrderVo v = new AbnormalOrderVo();
        v.id = src.id;
        v.abnormalNo = src.abnormalNo;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.payNo = src.payNo;
        v.tenantId = src.tenantId;
        v.poolType = src.poolType;
        v.firstSeenAt = src.firstSeenAt;
        v.deadlineAt = src.deadlineAt;
        v.queryCount = src.queryCount;
        v.lastQueryAt = src.lastQueryAt;
        v.status = src.status;
        v.handler = src.handler;
        v.resolution = src.resolution;
        v.reasonCode = src.reasonCode;
        v.closedAt = src.closedAt;
        return v;
    }

    public static List<AbnormalOrderVo> ofList(List<AbnormalOrderPO> src) {
        return src == null ? List.of() : src.stream().map(AbnormalOrderVo::of).toList();
    }

    public static PageResult<AbnormalOrderVo> ofPage(PageResult<AbnormalOrderPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
