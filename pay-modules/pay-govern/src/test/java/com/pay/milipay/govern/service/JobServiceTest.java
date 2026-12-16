package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import com.pay.milipay.govern.service.impl.JobServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.model.JobRecordPO;
import com.pay.milipay.govern.repository.JobRecordRepository;
import com.pay.milipay.govern.repository.JobShardRepository;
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

    @Mock private JobRecordRepository recordMapper;
    @Mock private JobShardRepository shardMapper;

    private JobService service() {
        return new JobServiceImpl(recordMapper, shardMapper);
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

    /** V103（S09 / §15.4.3）：start 落操作人与触发方式；失败 finish 落失败原因。 */
    @Test
    void start_records_operator_and_trigger_type() {
        when(recordMapper.selectCount(any())).thenReturn(0L);
        when(recordMapper.insert(any())).thenReturn(1);

        JobRecordPO manual = service().start("T-24", "U1", null, "MANUAL");
        JobRecordPO scheduled = service().start("T-24", "SYSTEM", null, "SCHEDULED");
        JobRecordPO defaulted = service().start("T-24", "U2", null);

        assertThat(manual.triggerType).isEqualTo("MANUAL");
        assertThat(manual.operator).isEqualTo("U1");
        assertThat(manual.rerunCount).isZero();
        assertThat(scheduled.triggerType).isEqualTo("SCHEDULED");
        assertThat(scheduled.operator).isEqualTo("SYSTEM");
        assertThat(defaulted.triggerType).isEqualTo("MANUAL");
    }

    /** V103（S09）：rerun 新建记录带 trigger_type=MANUAL 且累计 rerun_count 递增。 */
    @Test
    void rerun_increments_count_and_marks_manual() {
        JobRecordPO origin = record("T-24", LocalDateTime.now().minusHours(2));
        origin.rerunCount = 1;
        when(recordMapper.selectOne(any())).thenReturn(origin);

        JobRecordPO rerun = service().rerun("JB1", "U1", null, "retry");

        assertThat(rerun.triggerType).isEqualTo("MANUAL");
        assertThat(rerun.operator).isEqualTo("U1");
        assertThat(rerun.rerunCount).isEqualTo(2);
    }

    /** V103（S09）：finish(FAILED, failReason) 落失败原因；成功清空失败原因。 */
    @Test
    void finish_records_fail_reason_only_on_failure() {
        when(recordMapper.selectOne(any())).thenReturn(newRunning());
        JobRecordPO failed = service().finish("JB1", "FAILED", 10, 2, 100, "渠道超时");
        assertThat(failed.failReason).isEqualTo("渠道超时");

        when(recordMapper.selectOne(any())).thenReturn(newRunning());
        JobRecordPO success = service().finish("JB1", "SUCCESS", 10, 0, 100, "should be cleared");
        assertThat(success.failReason).isNull();
    }

    private JobRecordPO newRunning() {
        JobRecordPO po = new JobRecordPO();
        po.jobNo = "JB1";
        po.jobCode = "T-24";
        po.status = "RUNNING";
        return po;
    }

    /** V103（S09）：records 支持 trigger_type 与时间范围筛选（透传仓储层）。 */
    @Test
    void records_passes_trigger_type_and_time_range_to_repository() {
        java.time.LocalDateTime from = LocalDateTime.now().minusDays(1);
        java.time.LocalDateTime to = LocalDateTime.now();
        when(recordMapper.countFiltered("T-24", "FAILED", "MANUAL", from, to)).thenReturn(1L);
        when(recordMapper.selectPage("T-24", "FAILED", "MANUAL", from, to, 0, 20))
                .thenReturn(java.util.List.of(newRunning()));

        var page = service().records("T-24", "FAILED", "MANUAL", from, to, 1, 20);

        assertThat(page.total()).isEqualTo(1L);
        assertThat(page.list().get(0).jobCode).isEqualTo("T-24");
    }
}
