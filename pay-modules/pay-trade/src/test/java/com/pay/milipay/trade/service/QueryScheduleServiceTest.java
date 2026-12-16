package com.pay.milipay.trade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.trade.repository.QueryScheduleRepository;
import com.pay.milipay.trade.repository.model.QuerySchedulePO;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** S06：查单梯度 due/advance/耗尽。 */
class QueryScheduleServiceTest {

    private final QueryScheduleRepository repository = mock(QueryScheduleRepository.class);
    private final QueryScheduleService service = new QueryScheduleService(repository);

    @Test
    void noRowMeansDue() {
        when(repository.selectByPayNo("T1", "P1")).thenReturn(null);
        assertThat(service.due("T1", "P1", LocalDateTime.now())).isTrue();
    }

    @Test
    void futureNextQueryIsNotDue() {
        QuerySchedulePO po = new QuerySchedulePO();
        po.nextQueryAt = LocalDateTime.now().plusMinutes(1);
        po.exhausted = 0;
        when(repository.selectByPayNo("T1", "P1")).thenReturn(po);
        assertThat(service.due("T1", "P1", LocalDateTime.now())).isFalse();
    }

    @Test
    void exhaustedIsNeverDue() {
        QuerySchedulePO po = new QuerySchedulePO();
        po.exhausted = 1;
        when(repository.selectByPayNo("T1", "P1")).thenReturn(po);
        assertThat(service.due("T1", "P1", LocalDateTime.now())).isFalse();
    }

    @Test
    void advanceMarksExhaustedAfterSevenStages() {
        QuerySchedulePO po = new QuerySchedulePO();
        po.stage = 6;
        po.exhausted = 0;
        when(repository.selectByPayNo("T1", "P1")).thenReturn(po);

        boolean exhausted = service.advance("T1", "P1", "JSAPI", LocalDateTime.now());

        assertThat(exhausted).isTrue();
        verify(repository).advance(eq("T1"), eq("P1"), eq(7), any(), eq(1));
    }

    @Test
    void firstAdvanceInsertsSchedule() {
        when(repository.selectByPayNo("T1", "P1")).thenReturn(null);

        boolean exhausted = service.advance("T1", "P1", "JSAPI", LocalDateTime.now());

        assertThat(exhausted).isFalse();
        verify(repository).insert(any(QuerySchedulePO.class));
    }
}
