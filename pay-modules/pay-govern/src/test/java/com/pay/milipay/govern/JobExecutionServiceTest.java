package com.pay.milipay.govern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.entity.JobRecordPO;
import com.pay.milipay.govern.service.JobExecutionService;
import com.pay.milipay.govern.service.JobService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JobExecutionServiceTest {

    @Mock private JobService jobService;

    private JobRecordPO running(String code) {
        JobRecordPO po = new JobRecordPO();
        po.jobNo = "JB1";
        po.jobCode = code;
        po.status = "RUNNING";
        return po;
    }

    private JobRecordPO finished(String status) {
        JobRecordPO po = running("T-21");
        po.status = status;
        return po;
    }

    @Test
    void registered_executor_runs_and_finishes_success() {
        when(jobService.start(any(), any(), any())).thenReturn(running("T-21"));
        when(jobService.finish(any(), any(), anyInt(), anyInt(), anyInt())).thenReturn(finished("SUCCESS"));
        JobExecutor executor = new JobExecutor() {
            public String jobCode() { return "T-21"; }
            public Result execute(Integer shardNo) { return new Result(true, 3, 0, "ok"); }
        };

        JobRecordPO result = new JobExecutionService(jobService, List.of(executor))
                .execute("T-21", "U1", 0);

        assertThat(result.status).isEqualTo("SUCCESS");
    }

    @Test
    void missing_executor_finishes_failed() {
        when(jobService.start(any(), any(), any())).thenReturn(running("T-99"));
        when(jobService.finish(any(), any(), anyInt(), anyInt(), anyInt())).thenReturn(finished("FAILED"));

        JobRecordPO result = new JobExecutionService(jobService, List.of())
                .execute("T-99", "U1", null);

        assertThat(result.status).isEqualTo("FAILED");
    }
}
