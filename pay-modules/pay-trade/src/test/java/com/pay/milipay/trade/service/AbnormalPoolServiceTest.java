package com.pay.milipay.trade.service;

import com.pay.milipay.trade.*;
import com.pay.milipay.trade.service.*;
import com.pay.milipay.trade.repository.*;
import com.pay.milipay.trade.repository.model.*;

import com.pay.milipay.trade.service.impl.AbnormalPoolServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.trade.repository.model.AbnormalOrderPO;
import com.pay.milipay.trade.repository.AbnormalOrderRepository;
import com.pay.milipay.trade.service.AbnormalPoolService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * 24h 异常池终态回归（00 §2 / 01 G2 / 04 §6.3 / 07-5 TX-17）。
 * 改前失败：旧实现落 status=CLOSED；本用例断言必须为 RESOLVED。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AbnormalPoolServiceTest {

    @Mock private AbnormalOrderRepository mapper;
    @Captor private ArgumentCaptor<AbnormalOrderPO> captor;

    @Test
    void handling_order_cannot_jump_to_closed_without_resolved() {
        AbnormalOrderPO po = new AbnormalOrderPO();
        po.payNo = "P1";
        po.tenantId = "T1";
        po.poolType = "PENDING";
        po.status = "HANDLING";
        when(mapper.selectOne(any())).thenReturn(po);

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        new AbnormalPoolServiceImpl(mapper).close("T1", "P1", "PENDING",
                                "SUPPLEMENTED", "MANUAL", "U1"))
                .isInstanceOf(com.pay.milipay.common.error.BizException.class)
                .hasMessageContaining("RESOLVED");
    }

    @Test
    void expired_open_order_moves_to_resolved_not_closed() {
        AbnormalOrderPO po = new AbnormalOrderPO();
        po.payNo = "P1";
        po.tenantId = "T1";
        po.status = "OPEN";
        po.deadlineAt = LocalDateTime.now().minusMinutes(1);
        when(mapper.selectList(any())).thenReturn(List.of(po));

        int changed = new AbnormalPoolServiceImpl(mapper).autoCloseExpired(LocalDateTime.now());

        verify(mapper).update(captor.capture(), any());
        AbnormalOrderPO saved = captor.getValue();
        assertThat(changed).isEqualTo(1);
        assertThat(saved.status).isEqualTo("RESOLVED");
        assertThat(saved.resolution).isEqualTo("IGNORED");
        assertThat(saved.status).isNotEqualTo("CLOSED");
    }

    private AbnormalOrderPO conflictCase(String status) {
        AbnormalOrderPO po = new AbnormalOrderPO();
        po.payNo = "P1";
        po.tenantId = "T1";
        po.poolType = "STATUS_CONFLICT";
        po.status = status;
        return po;
    }

    @Test
    void dispose_keep_paid_closes_conflict_case() {
        when(mapper.selectOne(any())).thenReturn(conflictCase("OPEN"));

        AbnormalOrderPO disposed = new AbnormalPoolServiceImpl(mapper).dispose("T1", "P1", "STATUS_CONFLICT",
                AbnormalPoolService.Disposition.KEEP_PAID, "CHANNEL_CLOSED_AFTER_PAID", "U1");

        assertThat(disposed.status).isEqualTo("CLOSED");
        assertThat(disposed.resolution).isEqualTo("KEEP_PAID");
        assertThat(disposed.handler).isEqualTo("U1");
        assertThat(disposed.closedAt).isNotNull();
        verify(mapper).update(org.mockito.ArgumentMatchers.eq(disposed), any());
    }

    @Test
    void dispose_write_off_only_for_conflict_pool() {
        AbnormalOrderPO po = conflictCase("OPEN");
        po.poolType = "PENDING";
        when(mapper.selectOne(any())).thenReturn(po);

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        new AbnormalPoolServiceImpl(mapper).dispose("T1", "P1", "PENDING",
                                AbnormalPoolService.Disposition.WRITE_OFF, "MANUAL", "U1"))
                .isInstanceOf(com.pay.milipay.common.error.BizException.class)
                .hasMessageContaining("STATUS_CONFLICT");
    }

    @Test
    void dispose_refund_pending_keeps_case_resolved_for_refund_flow() {
        when(mapper.selectOne(any())).thenReturn(conflictCase("HANDLING"));

        AbnormalOrderPO disposed = new AbnormalPoolServiceImpl(mapper).dispose("T1", "P1", "STATUS_CONFLICT",
                AbnormalPoolService.Disposition.REFUND_PENDING, "CUSTOMER_CLAIM", "U1");

        assertThat(disposed.status).isEqualTo("RESOLVED");
        assertThat(disposed.resolution).isEqualTo("REFUND_PENDING");
        assertThat(disposed.closedAt).isNull();
    }

    @Test
    void disposed_case_cannot_be_disposed_again() {
        when(mapper.selectOne(any())).thenReturn(conflictCase("CLOSED"));

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        new AbnormalPoolServiceImpl(mapper).dispose("T1", "P1", "STATUS_CONFLICT",
                                AbnormalPoolService.Disposition.KEEP_PAID, "R", "U1"))
                .isInstanceOf(com.pay.milipay.common.error.BizException.class)
                .hasMessageContaining("不可重复处置");
    }
}
