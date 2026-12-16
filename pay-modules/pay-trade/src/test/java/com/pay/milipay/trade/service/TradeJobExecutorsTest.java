package com.pay.milipay.trade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** P0-13：T-18 只扫 UNKNOWN，T-19 复用"先查后关"入口。 */
class TradeJobExecutorsTest {

    @Test
    void t18_delegates_to_query_unknown_only() {
        TradeOrderService service = mock(TradeOrderService.class);
        when(service.queryUnknown(any())).thenReturn(3);

        com.pay.milipay.contracts.govern.JobExecutor.Result result =
                new UnknownTradeQueryJobExecutor(service).execute(0);

        assertThat(result.total()).isEqualTo(3);
        verify(service).queryUnknown(any(LocalDateTime.class));
        verify(service, org.mockito.Mockito.never()).queryPending(any());
    }

    @Test
    void t19_delegates_to_close_expired() {
        TradeOrderService service = mock(TradeOrderService.class);
        when(service.closeExpired(any())).thenReturn(2);

        com.pay.milipay.contracts.govern.JobExecutor.Result result =
                new ExpiredOrderCloseJobExecutor(service).execute(null);

        assertThat(result.total()).isEqualTo(2);
        verify(service).closeExpired(any(LocalDateTime.class));
    }

    @Test
    void registered_code_is_aligned_to_t22() {
        TradeOrderService service = mock(TradeOrderService.class);
        assertThat(new TradeQueryJobExecutor(service).jobCode()).isEqualTo("T-22");
    }
}
