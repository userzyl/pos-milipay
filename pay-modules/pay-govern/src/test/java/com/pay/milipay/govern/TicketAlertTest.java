package com.pay.milipay.govern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.govern.entity.AlertRecordPO;
import com.pay.milipay.govern.entity.TicketPO;
import com.pay.milipay.govern.mapper.AlertRecordMapper;
import com.pay.milipay.govern.mapper.TicketMapper;
import com.pay.milipay.govern.service.TicketAlertService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TicketAlertTest {

    @Mock private TicketMapper ticketMapper;
    @Mock private AlertRecordMapper alertMapper;

    private TicketAlertService service() {
        return new TicketAlertService(ticketMapper, alertMapper);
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
}
