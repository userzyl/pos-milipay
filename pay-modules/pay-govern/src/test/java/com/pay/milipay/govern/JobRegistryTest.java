package com.pay.milipay.govern;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.govern.service.JobRegistry;
import org.junit.jupiter.api.Test;

class JobRegistryTest {

    @Test
    void registers_all_38_jobs_with_fund_flags() {
        assertThat(JobRegistry.all()).hasSize(38);
        assertThat(JobRegistry.all()).filteredOn(JobRegistry.Definition::financial).hasSize(10);
        assertThat(JobRegistry.get("T-11").category()).isEqualTo("RECON");
        assertThat(JobRegistry.get("T-38").category()).isEqualTo("MAINT");
        assertThat(JobRegistry.get("T-99")).isNull();
    }
}
