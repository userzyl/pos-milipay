package com.pay.milipay.govern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.entity.JobRecordPO;
import com.pay.milipay.govern.mapper.JobRecordMapper;
import com.pay.milipay.govern.mapper.JobShardMapper;
import com.pay.milipay.govern.service.JobService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JobServiceTest {

    @Mock private JobRecordMapper recordMapper;
    @Mock private JobShardMapper shardMapper;

    private JobService service() {
        return new JobService(recordMapper, shardMapper);
    }

    private JobRecordPO record(String code, LocalDateTime finished) {
        JobRecordPO po = new JobRecordPO();
        po.jobNo = "JB1";
        po.jobCode = code;
        po.status = "SUCCESS";
        po.finishedAt = finished;
        return po;
    }

    @Test
    void fund_job_rerun_requires_different_approver() {
        when(recordMapper.selectOne(any())).thenReturn(record("T-03", LocalDateTime.now().minusDays(1)));

        assertThatThrownBy(() -> service().rerun("JB1", "U1", null, "retry"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service().rerun("JB1", "U1", "U1", "retry"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void fund_job_rerun_with_approver_creates_new_record() {
        when(recordMapper.selectOne(any())).thenReturn(record("T-03", LocalDateTime.now().minusDays(1)));

        JobRecordPO rerun = service().rerun("JB1", "U1", "U2", "retry");

        assertThat(rerun.rerunOf).isEqualTo("JB1");
        assertThat(rerun.status).isEqualTo("RUNNING");
    }

    @Test
    void recon_job_cannot_be_rerun_in_place() {
        when(recordMapper.selectOne(any())).thenReturn(record("T-11", LocalDateTime.now().minusDays(1)));

        assertThatThrownBy(() -> service().rerun("JB1", "U1", "U2", "retry"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("禁止原地重跑");
    }

    @Test
    void recent_second_rerun_requires_approval_even_for_non_fund_job() {
        when(recordMapper.selectOne(any())).thenReturn(record("T-24", LocalDateTime.now().minusMinutes(10)));

        assertThatThrownBy(() -> service().rerun("JB1", "U1", null, "retry"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批");
    }

    @Test
    void old_non_fund_job_rerun_does_not_require_approval() {
        when(recordMapper.selectOne(any())).thenReturn(record("T-24", LocalDateTime.now().minusHours(2)));

        assertThat(service().rerun("JB1", "U1", null, "retry").rerunOf).isEqualTo("JB1");
    }
}
