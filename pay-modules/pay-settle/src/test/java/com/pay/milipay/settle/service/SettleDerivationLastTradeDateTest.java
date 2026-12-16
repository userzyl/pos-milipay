package com.pay.milipay.settle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.mapper.SettleDerivationMapper;
import com.pay.milipay.settle.service.impl.SettleDerivationServiceImpl;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** P0-08：结算时点 D 取账期内最后一笔交易日；无交易拒绝出单。 */
class SettleDerivationLastTradeDateTest {

    @Test
    void lastTradeDateComesFromLedgerWithinTheMonth() {
        SettleDerivationMapper mapper = mock(SettleDerivationMapper.class);
        when(mapper.lastTradeDate(any(), any(), any())).thenReturn(LocalDate.of(2026, 11, 30));

        LocalDate date = new SettleDerivationServiceImpl(mapper).lastTradeDate("T1", "202611");

        assertThat(date).isEqualTo(LocalDate.of(2026, 11, 30));
        verify(mapper).lastTradeDate("T1",
                LocalDateTime.of(2026, 11, 1, 0, 0), LocalDateTime.of(2026, 12, 1, 0, 0));
    }

    @Test
    void noTradeInPeriodIsRejectedInsteadOfDefaultingToToday() {
        SettleDerivationMapper mapper = mock(SettleDerivationMapper.class);
        when(mapper.lastTradeDate(any(), any(), any())).thenReturn(null);

        assertThatThrownBy(() -> new SettleDerivationServiceImpl(mapper).lastTradeDate("T1", "202611"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无交易");
    }

    @Test
    void invalidPeriodIsRejected() {
        SettleDerivationMapper mapper = mock(SettleDerivationMapper.class);

        assertThatThrownBy(() -> new SettleDerivationServiceImpl(mapper).lastTradeDate("T1", "2026-11"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("yyyyMM");
    }
}
