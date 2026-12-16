package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.config.CapacityRedisFacade;
import com.pay.milipay.channel.service.impl.CapacityReservationServiceImpl;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** CHN-03：日额度 key 必须活到次日，确认按业务单号幂等。 */
class CapacityReservationServiceImplTest {

    private final CapacityRedisFacade redis = mock(CapacityRedisFacade.class);
    private final CapacityReservationService service = new CapacityReservationServiceImpl(redis);

    @Test
    void reserve_sets_expiry_at_least_until_midnight() {
        when(redis.reserve(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong())).thenReturn(1L);

        service.reserve("S1", 1000L, 100L, 1800L);

        ArgumentCaptor<Long> expireAt = ArgumentCaptor.forClass(Long.class);
        verify(redis).reserve(org.mockito.ArgumentMatchers.eq("capacity:S1:"
                        + LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)),
                org.mockito.ArgumentMatchers.eq(1000L), org.mockito.ArgumentMatchers.eq(100L),
                expireAt.capture());
        long midnight = LocalDate.now().plusDays(1)
                .atStartOfDay(ZoneId.systemDefault()).toEpochSecond();
        assertThat(expireAt.getValue()).isGreaterThanOrEqualTo(midnight);
    }

    @Test
    void confirm_uses_business_idempotency_key() {
        when(redis.confirmOnce("capacity:confirm:PAY1")).thenReturn(true);

        assertThat(service.confirm("S1", 100L, "PAY1")).isTrue();
        assertThat(service.confirm("S1", 100L, null)).isFalse();
    }
}
