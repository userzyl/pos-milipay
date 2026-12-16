package com.pay.milipay.govern.domain.constant;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.govern.domain.constant.JobRegistry;
import org.junit.jupiter.api.Test;

class JobRegistryTest {

    @Test
    void registers_all_40_jobs_with_fund_flags() {
        // 登记口径 = T-01～T-38 + T-LIFECYCLE + T-REFUND-QUERY + T-APPLYMENT-POLL（P-D3/V89）
        //           + T-SETTLE-PAYIN / T-GUARANTEE-COMPENSATE / T-KYC-REVIEW（V71）
        //           + T-QUALIFICATION-EXPIRE（V102）+ T-FREEZE-EXPIRE（V105）+ T-39（V106）
        //           + T-BALANCE-PATROL / T-PAYOUT-ARCHIVE / T-RECON-AUTO-REGISTER（V22 执行器登记）
        assertThat(JobRegistry.all()).hasSize(50);
        // 资金类：FUND 10 项 + T-REFUND-QUERY + T-22（M07 补）+ T-LIFECYCLE
        //         + T-SETTLE-PAYIN / T-GUARANTEE-COMPENSATE（V71）+ T-FREEZE-EXPIRE（V105）
        //         + T-BALANCE-PATROL / T-PAYOUT-ARCHIVE（V22）
        assertThat(JobRegistry.all()).filteredOn(JobRegistry.Definition::financial).hasSize(19);
        assertThat(JobRegistry.get("T-11").category()).isEqualTo("RECON");
        assertThat(JobRegistry.get("T-38").category()).isEqualTo("MAINT");
        assertThat(JobRegistry.get("T-BALANCE-PATROL").financial()).isTrue();
        assertThat(JobRegistry.get("T-PAYOUT-ARCHIVE").financial()).isTrue();
        assertThat(JobRegistry.get("T-RECON-AUTO-REGISTER").financial()).isFalse();
        assertThat(JobRegistry.get("T-99")).isNull();
    }

    @Test
    void static_baseline_matches_v102_v105_v106_v71_registrations() {
        // S09 收尾：静态基线与迁移登记一致性（缺哪补哪，防两边漂移）
        assertThat(JobRegistry.get("T-QUALIFICATION-EXPIRE")).isNotNull();
        assertThat(JobRegistry.get("T-QUALIFICATION-EXPIRE").category()).isEqualTo("MAINT");
        assertThat(JobRegistry.get("T-QUALIFICATION-EXPIRE").financial()).isFalse();

        assertThat(JobRegistry.get("T-FREEZE-EXPIRE")).isNotNull();
        assertThat(JobRegistry.get("T-FREEZE-EXPIRE").category()).isEqualTo("FUND");
        assertThat(JobRegistry.get("T-FREEZE-EXPIRE").financial()).isTrue();

        assertThat(JobRegistry.get("T-39")).isNotNull();
        assertThat(JobRegistry.get("T-39").category()).isEqualTo("ALERT");
        assertThat(JobRegistry.get("T-39").financial()).isFalse();

        assertThat(JobRegistry.get("T-SETTLE-PAYIN").financial()).isTrue();
        assertThat(JobRegistry.get("T-GUARANTEE-COMPENSATE").financial()).isTrue();
        assertThat(JobRegistry.get("T-KYC-REVIEW")).isNotNull();
    }

    @Test
    void includes_lifecycle_and_refund_query_previously_missing() {
        // B-08：原实现 38 项漏登记这两项，导致改 cron 需发版且无法在管理面看到
        assertThat(JobRegistry.get("T-LIFECYCLE")).isNotNull();
        assertThat(JobRegistry.get("T-LIFECYCLE").category()).isEqualTo("MAINT");
        assertThat(JobRegistry.get("T-LIFECYCLE").financial()).isTrue();

        assertThat(JobRegistry.get("T-REFUND-QUERY")).isNotNull();
        assertThat(JobRegistry.get("T-REFUND-QUERY").category()).isEqualTo("TRADE");
        assertThat(JobRegistry.get("T-REFUND-QUERY").financial()).isTrue();
    }

    @Test
    void jobCodesAreUnique() {
        assertThat(JobRegistry.all().stream().map(JobRegistry.Definition::code).distinct().count())
                .isEqualTo(JobRegistry.all().size());
    }
}
