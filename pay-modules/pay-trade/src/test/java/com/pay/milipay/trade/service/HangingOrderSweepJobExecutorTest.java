package com.pay.milipay.trade.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.trade.mapper.PayOrderMapper;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** T-23：挂单兜底关单，单笔失败隔离，close 内部先查单。 */
class HangingOrderSweepJobExecutorTest {

    @Test
    void closes_each_hanging_order_and_isolates_failure() {
        PayOrderMapper mapper = mock(PayOrderMapper.class);
        PayOrderPO first = new PayOrderPO();
        first.tenantId = "T1";
        first.payNo = "P1";
        PayOrderPO second = new PayOrderPO();
        second.tenantId = "T1";
        second.payNo = "P2";
        when(mapper.selectHangingExpired(any(), eq(200))).thenReturn(List.of(first, second));

        TradeOrderService service = mock(TradeOrderService.class);
        when(service.close("T1", "P2")).thenThrow(new IllegalStateException("channel unknown"));

        JobExecutor.Result result = new HangingOrderSweepJobExecutor(mapper, service).execute(0);

        verify(service).close("T1", "P1");
        assertThat(result.success()).isFalse();
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.fail()).isEqualTo(1);
    }

    @Test
    void returns_zero_when_nothing_hanging() {
        PayOrderMapper mapper = mock(PayOrderMapper.class);
        when(mapper.selectHangingExpired(any(), eq(200))).thenReturn(List.of());
        JobExecutor.Result result = new HangingOrderSweepJobExecutor(mapper,
                mock(TradeOrderService.class)).execute(0);
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isZero();
    }
}
