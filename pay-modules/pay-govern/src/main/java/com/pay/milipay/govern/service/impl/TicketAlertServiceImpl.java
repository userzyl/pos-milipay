package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.model.AlertRecordPO;
import com.pay.milipay.govern.repository.model.TicketMessagePO;
import com.pay.milipay.govern.repository.model.TicketPO;
import com.pay.milipay.govern.repository.AlertRecordRepository;
import com.pay.milipay.govern.repository.TicketMessageRepository;
import com.pay.milipay.govern.repository.TicketRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 工单与告警（P2-12）：首响/解决分开记；SLA 按优先级；告警 P0–P3 认领/恢复留痕。 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TicketAlertServiceImpl implements TicketAlertService {

    private static final Set<String> TICKET_TYPES =
            Set.of("FUND", "APPLY", "TECH", "CONSULT", "COMPLAINT");
    private static final Set<String> PRIORITIES = Set.of("P0", "P1", "P2", "P3");
    private static final Set<String> SOURCES = Set.of("DISPUTE", "DIFF", "ALERT", "MERCHANT");

    private final TicketRepository ticketMapper;
    private final AlertRecordRepository alertMapper;
    private final TicketMessageRepository messageMapper;

    /** §15.5：告警静默（可选装配；未装配时不做静默判定，不伪造）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.govern.service.AlertSilenceService> alertSilenceProvider;

    public TicketAlertServiceImpl(TicketRepository ticketMapper, AlertRecordRepository alertMapper,
                                  TicketMessageRepository messageMapper) {
        this.ticketMapper = ticketMapper;
        this.alertMapper = alertMapper;
        this.messageMapper = messageMapper;
    }

    public TicketPO createTicket(String ticketType, String tenantId, String priority, String source,
                                 String subject) {
        if (ticketType == null || !TICKET_TYPES.contains(ticketType)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "工单类型非法: " + ticketType);
        }
        if (subject == null || subject.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "工单标题不能为空");
        }
        String normalizedPriority = priority == null || priority.isBlank() ? "P2" : priority;
        if (!PRIORITIES.contains(normalizedPriority)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "工单优先级非法: " + priority);
        }
        // T-105 source 字典没有 PARTNER：服务商自助提单归入 MERCHANT 来源。
        String normalizedSource = source == null || source.isBlank() ? "MERCHANT"
                : "PARTNER".equals(source) ? "MERCHANT" : source;
        if (!SOURCES.contains(normalizedSource)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "工单来源非法: " + source);
        }
        TicketPO po = new TicketPO();
        po.ticketNo = "TK" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.ticketType = ticketType;
        po.tenantId = tenantId;
        po.priority = normalizedPriority;
        po.source = normalizedSource;
        po.subject = subject;
        po.status = "OPEN";
        ticketMapper.insert(po);
        return po;
    }

    @Override
    public TicketMessagePO reply(String tenantId, String ticketNo, String senderType,
                                 String senderId, String content) {
        if (content == null || content.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "回复内容不能为空");
        }
        // 发送方字典：服务商 / 平台 / 商户；非法值直接拒绝（B4B-P1-1/P2-9）。
        if (!Set.of("PARTNER", "PLATFORM", "MERCHANT").contains(senderType)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "工单发送方非法: " + senderType);
        }
        TicketPO ticket = ticket(tenantId, ticketNo);
        if ("CLOSED".equals(ticket.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "已关闭工单不可回复");
        }
        TicketMessagePO message = new TicketMessagePO();
        message.messageNo = "TM" + System.currentTimeMillis()
                + UUID.randomUUID().toString().substring(0, 4);
        message.ticketNo = ticketNo;
        message.tenantId = tenantId;
        message.senderType = senderType;
        message.senderId = senderId;
        message.content = content;
        messageMapper.insert(message);
        if (ticket.firstRespAt == null) {
            LocalDateTime now = LocalDateTime.now();
            ticket.firstRespAt = now;
            long minutes = Duration.between(
                    ticket.createdAt == null ? now : ticket.createdAt, now).toMinutes();
            ticket.slaOk = minutes <= firstRespSlaMinutes(ticket.ticketType) ? 1 : 0;
            if ("OPEN".equals(ticket.status) || "WAITING".equals(ticket.status)) {
                ticket.status = "HANDLING";
            }
            ticketMapper.updateById(ticket);
        }
        return message;
    }

    /** 07-7 §2.6 首响时限：资金/投诉 30 分钟、进件 2 小时、技术 1 小时、咨询 4 小时。 */
    static long firstRespSlaMinutes(String ticketType) {
        return switch (ticketType == null ? "" : ticketType) {
            case "FUND", "COMPLAINT" -> 30;
            case "APPLY" -> 120;
            case "TECH" -> 60;
            case "CONSULT" -> 240;
            default -> 240;
        };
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

    public List<TicketPO> ticketsByTenant(String tenantId, String status) {
        requireTenant(tenantId);
        Query<TicketPO> q = new Query<TicketPO>().eq("tenant_id", tenantId).orderByDesc("id");
        if (status != null && !status.isBlank()) q.eq("status", status);
        return ticketMapper.selectList(q);
    }

    public TicketPO ticket(String tenantId, String ticketNo) {
        requireTenant(tenantId);
        TicketPO po = ticketMapper.selectOne(new Query<TicketPO>()
                .eq("tenant_id", tenantId).eq("ticket_no", ticketNo).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "缺少租户，拒绝跨租户查询");
        }
    }

    public List<TicketPO> tickets(String status) {
        Query<TicketPO> q = new Query<TicketPO>().orderByDesc("id");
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
        // §15.5：命中生效中的静默只落告警记录、不通知；到期自动恢复由 AlertSilenceService 定时置 EXPIRED
        com.pay.milipay.govern.service.AlertSilenceService silence =
                alertSilenceProvider == null ? null : alertSilenceProvider.getIfAvailable();
        if (silence != null && silence.isSilenced(ruleCode, po.firedAt)) {
            po.notifyChannels = "SILENCED";
        }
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
        Query<AlertRecordPO> q = new Query<AlertRecordPO>().orderByDesc("id");
        if (level != null && !level.isBlank()) q.eq("level", level);
        return alertMapper.selectList(q);
    }

    private TicketPO requireTicket(String no) {
        TicketPO po = ticketMapper.selectOne(new Query<TicketPO>()
                .eq("ticket_no", no).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }

    private AlertRecordPO requireAlert(String no) {
        AlertRecordPO po = alertMapper.selectOne(new Query<AlertRecordPO>()
                .eq("alert_no", no).last("LIMIT 1"));
        if (po == null) throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        return po;
    }
}
