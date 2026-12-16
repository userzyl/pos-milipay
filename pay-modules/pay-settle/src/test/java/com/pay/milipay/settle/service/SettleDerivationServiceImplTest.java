package com.pay.milipay.settle.service;

import com.pay.milipay.settle.mapper.SettleDerivationMapper;
import com.pay.milipay.settle.service.impl.SettleDerivationServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SettleDerivationServiceImplTest {

    private final SettleDerivationMapper mapper = mock(SettleDerivationMapper.class);
    private final SettleDerivationServiceImpl service = new SettleDerivationServiceImpl(mapper);

    @Test
    void derives_five_items_from_entry_biz_type_and_account() {
        when(mapper.sumByBizType(any(), any(), any())).thenReturn(List.of(
                row("PAY_IN", "1101", 10000, 0),
                row("PAY_IN", "4001", 0, 60),
                row("REFUND_OUT", "2001", 1000, 0),
                row("SPLIT", "2002", 3000, 0),
                row("ADJUST", "4002", 0, 200)));

        SettleDerivationService.Derived d = service.derive("T1", "202612");

        assertThat(d.gross()).isEqualTo(10000);
        assertThat(d.fee()).isEqualTo(60);
        assertThat(d.refundAmt()).isEqualTo(1000);
        assertThat(d.splitAmt()).isEqualTo(3000);
        assertThat(d.penaltyAndArrears()).isEqualTo(200);
    }

    @Test
    void derives_by_merchant_and_daily_period() {
        when(mapper.sumByBizTypeMch(any(), any(), any(), any())).thenReturn(
                List.of(row("PAY_IN", "1101", 500, 0)));

        SettleDerivationService.Derived d = service.derive("T1", "M1", "20261201");

        assertThat(d.gross()).isEqualTo(500);
        verify(mapper).sumByBizTypeMch(eq("T1"), eq("M1"),
                eq(LocalDateTime.of(2026, 12, 1, 0, 0)),
                eq(LocalDateTime.of(2026, 12, 2, 0, 0)));
    }

    @Test
    void unassigned_uses_period_window() {
        when(mapper.selectUnassigned(any(), any(), any())).thenReturn(List.of());
        assertThat(service.unassigned("T1", "20261201")).isEmpty();
    }

    @Test
    void invalid_period_is_rejected() {
        assertThatThrownBy(() -> service.derive("T1", "2026-12"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("yyyyMM");
    }

    private Map<String, Object> row(String bizType, String accountCode, long debit, long credit) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("bizType", bizType);
        row.put("accountCode", accountCode);
        row.put("debitSum", debit);
        row.put("creditSum", credit);
        return row;
    }
}
