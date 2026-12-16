package com.pay.milipay.channel.service;

import com.pay.milipay.channel.repository.SourceCapacityRepository;
import com.pay.milipay.channel.repository.model.SourceCapacityPO;
import com.pay.milipay.channel.service.impl.CapacityReservationApiImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class CapacityReservationApiImplTest {

    private final CapacityReservationService reservation = mock(CapacityReservationService.class);
    private final SourceCapacityRepository capacityMapper = mock(SourceCapacityRepository.class);

    private CapacityReservationApiImpl api() {
        return new CapacityReservationApiImpl(reservation, capacityMapper);
    }

    @Test
    void reserve_uses_temp_limit_when_not_expired() {
        SourceCapacityPO cap = new SourceCapacityPO();
        cap.sourceNo = "S1";
        cap.dailyLimit = 1000L;
        cap.tempLimit = 500L;
        cap.tempExpireAt = LocalDateTime.now().plusHours(1);
        when(capacityMapper.selectOne(any())).thenReturn(cap);
        when(reservation.reserve(eq("S1"), eq(500L), eq(100L), eq(900L))).thenReturn(true);

        assertThat(api().reserve("S1", 100L, 900L)).isTrue();
        verify(reservation).reserve("S1", 500L, 100L, 900L);
    }

    @Test
    void reserve_falls_back_to_daily_limit_without_temp() {
        SourceCapacityPO cap = new SourceCapacityPO();
        cap.sourceNo = "S1";
        cap.dailyLimit = 1000L;
        when(capacityMapper.selectOne(any())).thenReturn(cap);
        when(reservation.reserve(eq("S1"), eq(1000L), eq(100L), eq(900L))).thenReturn(true);

        assertThat(api().reserve("S1", 100L, 900L)).isTrue();
    }

    @Test
    void reserve_rejects_non_positive_amount() {
        assertThat(api().reserve("S1", 0L, 900L)).isFalse();
    }

    @Test
    void confirm_is_idempotent_and_updates_db_usage_once() {
        when(reservation.confirm("S1", 100L, "PAY1")).thenReturn(true);

        assertThat(api().confirm("S1", 100L, "PAY1")).isTrue();
        verify(capacityMapper).update(org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any());

        when(reservation.confirm("S1", 100L, "PAY1")).thenReturn(false);
        assertThat(api().confirm("S1", 100L, "PAY1")).isFalse();
    }
}
