package com.pay.milipay.govern.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.entity.AlertRecordPO;
import com.pay.milipay.govern.entity.TicketPO;
import com.pay.milipay.govern.mapper.AlertRecordMapper;
import com.pay.milipay.govern.mapper.TicketMapper;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 工单与告警（P2-12）：首响/解决分开记；SLA 按优先级；告警 P0–P3 认领/恢复留痕。 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TicketAlertService {

    private final TicketMapper ticketMapper;
    private final AlertRecordMapper alertMapper;

    public TicketAlertService(TicketMapper ticketMapper, AlertRecordMapper alertMapper) {
        this.ticketMapper = ticketMapper;
        this.alertMapper = alertMapper;
    }

    public TicketPO createTicket(String ticketType, String tenantId, String priority, String source,
                                 String subject) {
        TicketPO po = new TicketPO();
        po.ticketNo = "TK" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.ticketType = ticketType;
        po.tenantId = tenantId;
        po.priority = priority == null ? "P2" : priority;
        po.source = source;
        po.subject = subject;
        po.status = "OPEN";
        ticketMapper.insert(po);
        return po;
    }

    public TicketPO assign(String ticketNo, String assignee) {
        TicketPO po = requireTicket(ticketNo);
        if ("CLOSED".equals(po.status) || "RESOLVED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        po.assignee = assignee;
        po.status = "HANDLING";
        po.firstRespAt = LocalDateTime.now();
        long slaHours = switch (po.priority) {
            case "P0" -> 1;
            case "P1" -> 4;
            case "P3" -> 24;
            default -> 8;
        };
        po.slaOk = Duration.between(po.createdAt == null ? LocalDateTime.now() : po.createdAt,
                po.firstRespAt).toHours() <= slaHours ? 1 : 0;
        ticketMapper.updateById(po);
        return po;
    }

    public TicketPO resolve(String ticketNo) {
        TicketPO po = requireTicket(ticketNo);
        po.status = "RESOLVED";
        po.resolvedAt = LocalDateTime.now();
        ticketMapper.updateById(po);
        return po;
    }

    public List<TicketPO> tickets(String status) {
        QueryWrapper<TicketPO> q = new QueryWrapper<TicketPO>().orderByDesc("id");
        if (status != null && !status.isBlank()) q.eq("status", status);
        return ticketMapper.selectList(q);
    }

    public AlertRecordPO raiseAlert(String level, String ruleCode, String objectRef) {
        AlertRecordPO po = new AlertRecordPO();
        po.alertNo = "AL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.level = level;
        po.ruleCode = ruleCode;
        po.objectRef = objectRef;
        po.firedAt = LocalDateTime.now();
        alertMapper.insert(po);
        return po;
    }

    public AlertRecordPO ackAlert(String alertNo, String handler) {
        AlertRecordPO po = requireAlert(alertNo);
        po.ackedAt = LocalDateTime.now();
        po.handler = handler;
        alertMapper.updateById(po);
        return po;
    }

    public AlertRecordPO resolveAlert(String alertNo) {
        AlertRecordPO po = requireAlert(alertNo);
        po.resolvedAt = LocalDateTime.now();
        alertMapper.updateById(po);
        return po;
    }

    public List<AlertRecordPO> alerts(String level) {
        QueryWrapper<AlertRecordPO> q = new QueryWrapper<AlertRecordPO>().orderByDesc("id");
        if (level != null && !level.isBlank()) q.eq("level", level);
        return alertMapper.selectList(q);
    }

    private TicketPO requireTicket(String no) {
        TicketPO po = ticketMapper.selectOne(new QueryWrapper<TicketPO>()
                .eq("ticket_no", no).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }

    private AlertRecordPO requireAlert(String no) {
        AlertRecordPO po = alertMapper.selectOne(new QueryWrapper<AlertRecordPO>()
                .eq("alert_no", no).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }
}
