package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import com.pay.milipay.govern.service.impl.TicketAlertServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.govern.repository.model.AlertRecordPO;
import com.pay.milipay.govern.repository.model.TicketMessagePO;
import com.pay.milipay.govern.repository.model.TicketPO;
import com.pay.milipay.govern.repository.AlertRecordRepository;
import com.pay.milipay.govern.repository.TicketMessageRepository;
import com.pay.milipay.govern.repository.TicketRepository;
import com.pay.milipay.govern.service.TicketAlertService;
import com.pay.milipay.common.error.BizException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TicketAlertTest {

    @Mock private TicketRepository ticketMapper;
    @Mock private AlertRecordRepository alertMapper;
    @Mock private TicketMessageRepository messageMapper;

    private TicketAlertService service() {
        return new TicketAlertServiceImpl(ticketMapper, alertMapper, messageMapper);
    }

    @Test
    void assign_sets_first_response_and_sla() {
        TicketPO po = new TicketPO();
        po.ticketNo = "TK1";
        po.status = "OPEN";
        po.priority = "P1";
        po.createdAt = LocalDateTime.now().minusHours(1);
        when(ticketMapper.selectOne(any())).thenReturn(po);

        TicketPO handled = service().assign("TK1", "U1");

        assertThat(handled.status).isEqualTo("HANDLING");
        assertThat(handled.firstRespAt).isNotNull();
        assertThat(handled.slaOk).isEqualTo(1);
    }

    @Test
    void alert_ack_and_resolve_keep_timestamps() {
        AlertRecordPO po = new AlertRecordPO();
        po.alertNo = "AL1";
        po.level = "P0";
        when(alertMapper.selectOne(any())).thenReturn(po);

        AlertRecordPO acked = service().ackAlert("AL1", "U1");
        assertThat(acked.ackedAt).isNotNull();
        assertThat(acked.handler).isEqualTo("U1");
        assertThat(service().resolveAlert("AL1").resolvedAt).isNotNull();
    }

    @Test
    void ticket_resolution_sets_resolved_at() {
        TicketPO po = new TicketPO();
        po.ticketNo = "TK1";
        po.status = "HANDLING";
        when(ticketMapper.selectOne(any())).thenReturn(po);

        assertThat(service().resolve("TK1").resolvedAt).isNotNull();
    }

    @Test
    void partner_source_maps_to_t105_merchant_and_type_priority_are_validated() {
        TicketPO created = service().createTicket("TECH", "T1", "P1", "PARTNER", "无法登录");
        assertThat(created.source).isEqualTo("MERCHANT");
        assertThat(created.ticketType).isEqualTo("TECH");
        assertThatThrownBy(() -> service().createTicket("UNKNOWN", "T1", "P1", "PARTNER", "x"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service().createTicket("TECH", "T1", "PX", "PARTNER", "x"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service().createTicket("TECH", "T1", "P1", "PARTNER", null))
                .isInstanceOf(BizException.class);
    }

    @Test
    void partner_reply_inserts_message_and_sets_first_response_sla() {
        TicketPO ticket = new TicketPO();
        ticket.ticketNo = "TK1";
        ticket.tenantId = "T1";
        ticket.ticketType = "FUND";
        ticket.status = "OPEN";
        ticket.createdAt = LocalDateTime.now().minusMinutes(10);
        when(ticketMapper.selectOne(any())).thenReturn(ticket);

        TicketMessagePO message = service().reply("T1", "TK1", "PARTNER", "U1", "已收到");

        ArgumentCaptor<TicketMessagePO> captor = ArgumentCaptor.forClass(TicketMessagePO.class);
        org.mockito.Mockito.verify(messageMapper).insert(captor.capture());
        assertThat(captor.getValue().senderType).isEqualTo("PARTNER");
        assertThat(captor.getValue().tenantId).isEqualTo("T1");
        assertThat(message.content).isEqualTo("已收到");
        assertThat(ticket.firstRespAt).isNotNull();
        assertThat(ticket.status).isEqualTo("HANDLING");
        assertThat(ticket.slaOk).isEqualTo(1);
    }

    @Test
    void merchant_sender_type_is_legal_but_mch_is_rejected() {
        TicketPO ticket = new TicketPO();
        ticket.ticketNo = "TK1";
        ticket.tenantId = "T1";
        ticket.ticketType = "TECH";
        ticket.status = "OPEN";
        ticket.createdAt = LocalDateTime.now();
        when(ticketMapper.selectOne(any())).thenReturn(ticket);

        service().reply("T1", "TK1", "MERCHANT", "U1", "ok");
        assertThatThrownBy(() -> service().reply("T1", "TK1", "MCH", "U1", "bad"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("发送方");
    }

    @Test
    void reply_to_cross_tenant_ticket_is_same_shape_404() {
        when(ticketMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service().reply("T1", "TK_OTHER", "PARTNER", "U1", "x"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
    }

    @Test
    void ticket_list_rejects_blank_tenant() {
        assertThatThrownBy(() -> service().ticketsByTenant(" ", null))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
    }
}
