package com.pay.milipay.govern.domain.support;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.domain.constant.JobRegistry;
import com.pay.milipay.govern.domain.support.JobShardPlanner;
import com.pay.milipay.govern.service.JobCronValidator;
import java.util.List;
import org.junit.jupiter.api.Test;

class JobShardPlannerTest {

    @Test
    void all_registered_crons_are_valid() {
        assertThat(JobRegistry.all()).allSatisfy(d -> assertThat(JobCronValidator.validCron(d.cron())).isTrue());
    }

    @Test
    void single_dimension_uses_one_shard() {
        List<JobShardPlanner.Shard> shards = JobShardPlanner.plan("SINGLE", 1, List.of("a", "b"));
        assertThat(shards).hasSize(1);
        assertThat(shards.get(0).keys()).containsExactly("a", "b");
    }

    @Test
    void mod_dimension_is_deterministic_and_complete() {
        List<JobShardPlanner.Shard> shards = JobShardPlanner.plan("MOD", 4,
                List.of("T1", "T2", "T3", "T4", "T5"));
        int total = shards.stream().mapToInt(s -> s.keys().size()).sum();
        assertThat(total).isEqualTo(5);
        assertThat(JobShardPlanner.plan("MOD", 4, List.of("T1")).get(0).keys())
                .isEqualTo(JobShardPlanner.plan("MOD", 4, List.of("T1")).get(0).keys());
    }

    @Test
    void invalid_shard_count_rejected() {
        assertThatThrownBy(() -> JobShardPlanner.plan("MOD", 0, List.of("T1")))
                .isInstanceOf(BizException.class);
    }
}
