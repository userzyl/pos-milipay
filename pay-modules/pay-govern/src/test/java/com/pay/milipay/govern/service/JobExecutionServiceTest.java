package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import com.pay.milipay.govern.service.impl.JobExecutionServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.repository.model.JobRecordPO;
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
        when(jobService.start(any(), any(), any(), any())).thenReturn(running("T-21"));
        when(jobService.finish(any(), any(), anyInt(), anyInt(), anyInt(), any())).thenReturn(finished("SUCCESS"));
        JobExecutor executor = new JobExecutor() {
            public String jobCode() { return "T-21"; }
            public Result execute(Integer shardNo) { return new Result(true, 3, 0, "ok"); }
        };

        JobRecordPO result = new JobExecutionServiceImpl(jobService, List.of(executor))
                .execute("T-21", "U1", 0);

        assertThat(result.status).isEqualTo("SUCCESS");
    }

    @Test
    void missing_executor_finishes_failed() {
        when(jobService.start(any(), any(), any(), any())).thenReturn(running("T-99"));
        when(jobService.finish(any(), any(), anyInt(), anyInt(), anyInt(), any())).thenReturn(finished("FAILED"));

        JobRecordPO result = new JobExecutionServiceImpl(jobService, List.of())
                .execute("T-99", "U1", null);

        assertThat(result.status).isEqualTo("FAILED");
    }

    @Test
    void unregistered_job_uses_placeholder_and_stays_failed() {
        when(jobService.start(any(), any(), any(), any())).thenReturn(running("T-01"));
        when(jobService.finish(any(), any(), anyInt(), anyInt(), anyInt(), any())).thenReturn(finished("FAILED"));

        JobRecordPO result = new JobExecutionServiceImpl(jobService, List.of(),
                new com.pay.milipay.govern.service.impl.PlaceholderJobExecutor())
                .execute("T-01", "U1", 0);

        assertThat(result.status).isEqualTo("FAILED");
    }

    @Test
    void consecutive_failures_raise_p0_alert_once() {
        JobRecordRepository repository = org.mockito.Mockito.mock(JobRecordRepository.class);
        com.pay.milipay.contracts.govern.AlertApi alertApi =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.govern.AlertApi.class);
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.AlertApi> provider =
                org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(alertApi);
        when(alertApi.existsOpen("JOB_FAILED", "T-21")).thenReturn(false);
        JobRecordPO previous = finished("FAILED");
        JobRecordPO current = finished("FAILED");
        when(repository.selectList(any())).thenReturn(List.of(current, previous));
        when(jobService.start(any(), any(), any(), any())).thenReturn(running("T-21"));
        when(jobService.finish(any(), any(), anyInt(), anyInt(), anyInt(), any())).thenReturn(finished("FAILED"));
        JobExecutor executor = new JobExecutor() {
            public String jobCode() { return "T-21"; }
            public Result execute(Integer shardNo) { return new Result(false, 0, 1, "boom"); }
        };

        new JobExecutionServiceImpl(jobService, List.of(executor),
                new com.pay.milipay.govern.service.impl.PlaceholderJobExecutor(), repository, provider, null, null)
                .execute("T-21", "U1", 0);

        org.mockito.Mockito.verify(alertApi).raise("P0", "JOB_FAILED", "T-21");
    }

    @Test
    void financialJobManualExecutionRequiresApprovedConfirmation() {
        com.pay.milipay.contracts.govern.DualConfirmationApi dual =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.govern.DualConfirmationApi.class);
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.DualConfirmationApi> dualProvider =
                org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class);
        when(dualProvider.getIfAvailable()).thenReturn(dual);
        when(jobService.start(any(), any(), any(), any())).thenReturn(running("T-22"));
        when(jobService.finish(any(), any(), anyInt(), anyInt(), anyInt(), any())).thenReturn(finished("SUCCESS"));
        JobExecutor executor = new JobExecutor() {
            public String jobCode() { return "T-22"; }
            public Result execute(Integer shardNo) { return new Result(true, 1, 0, "ok"); }
        };

        new JobExecutionServiceImpl(jobService, List.of(executor),
                new com.pay.milipay.govern.service.impl.PlaceholderJobExecutor(),
                org.mockito.Mockito.mock(JobRecordRepository.class), null, dualProvider, null)
                .execute("T-22", "U1", 0, 9L);

        org.mockito.Mockito.verify(dual).assertConfirmed(
                org.mockito.ArgumentMatchers.eq("JOB_EXECUTE"),
                org.mockito.ArgumentMatchers.startsWith("JOB_EXECUTE:T-22:"),
                org.mockito.ArgumentMatchers.eq(9L),
                org.mockito.ArgumentMatchers.eq("U1"));
    }

    @Test
    void single_failure_does_not_alert() {
        JobRecordRepository repository = org.mockito.Mockito.mock(JobRecordRepository.class);
        com.pay.milipay.contracts.govern.AlertApi alertApi =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.govern.AlertApi.class);
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.AlertApi> provider =
                org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(alertApi);
        when(repository.selectList(any())).thenReturn(List.of(finished("FAILED"), finished("SUCCESS")));
        when(jobService.start(any(), any(), any(), any())).thenReturn(running("T-21"));
        when(jobService.finish(any(), any(), anyInt(), anyInt(), anyInt(), any())).thenReturn(finished("FAILED"));
        JobExecutor executor = new JobExecutor() {
            public String jobCode() { return "T-21"; }
            public Result execute(Integer shardNo) { return new Result(false, 0, 1, "boom"); }
        };

        new JobExecutionServiceImpl(jobService, List.of(executor),
                new com.pay.milipay.govern.service.impl.PlaceholderJobExecutor(), repository, provider, null, null)
                .execute("T-21", "U1", 0);

        org.mockito.Mockito.verify(alertApi, org.mockito.Mockito.never())
                .raise(any(), any(), any());
    }
}
