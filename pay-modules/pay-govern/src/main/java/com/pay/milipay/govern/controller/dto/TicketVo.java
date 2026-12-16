package com.pay.milipay.govern.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.govern.repository.model.TicketPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** TicketPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 TicketPO。 */
@Schema(name = "TicketPO")
public class TicketVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String ticketNo;
    public String ticketType;
    public String tenantId;
    public String priority;
    public String source;
    public String subject;
    public String status;
    public String assignee;
    public LocalDateTime firstRespAt;
    public LocalDateTime resolvedAt;
    public Integer slaOk;
    /** 首响时限 = 创建时刻 + 类型 SLA（07-7 §2.6）；创建时刻为空时为空。 */
    public LocalDateTime firstRespDeadline;

    public static TicketVo of(TicketPO src) {
        if (src == null) {
            return null;
        }
        TicketVo v = new TicketVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.ticketNo = src.ticketNo;
        v.ticketType = src.ticketType;
        v.tenantId = src.tenantId;
        v.priority = src.priority;
        v.source = src.source;
        v.subject = src.subject;
        v.status = src.status;
        v.assignee = src.assignee;
        v.firstRespAt = src.firstRespAt;
        v.resolvedAt = src.resolvedAt;
        v.slaOk = src.slaOk;
        v.firstRespDeadline = deadline(src);
        return v;
    }

    /** 07-7 §2.6：资金/投诉 30 分钟、进件 2 小时、技术 1 小时、咨询 4 小时。 */
    public static LocalDateTime deadline(TicketPO src) {
        if (src == null || src.createdAt == null) {
            return null;
        }
        long minutes = switch (src.ticketType == null ? "" : src.ticketType) {
            case "FUND", "COMPLAINT" -> 30;
            case "APPLY" -> 120;
            case "TECH" -> 60;
            case "CONSULT" -> 240;
            default -> 240;
        };
        return src.createdAt.plusMinutes(minutes);
    }

    public static List<TicketVo> ofList(List<TicketPO> src) {
        return src == null ? List.of() : src.stream().map(TicketVo::of).toList();
    }

    public static PageResult<TicketVo> ofPage(PageResult<TicketPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
