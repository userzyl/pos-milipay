package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.JobDefinitionRepository;
import com.pay.milipay.govern.repository.model.JobDefinitionPO;
import com.pay.milipay.govern.service.impl.JobDefinitionServiceImpl;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** §15.4.2 / AUD-15 / B-08：任务定义七条验收要点。 */
class JobDefinitionServiceTest {

    private JobDefinitionRepository repository;
    private JobDefinitionService service;

    @BeforeEach
    void setUp() {
        repository = mock(JobDefinitionRepository.class);
        service = new JobDefinitionServiceImpl(repository);
        when(repository.insert(any())).thenReturn(1);
        when(repository.updateById(any())).thenReturn(1);
        when(repository.selectCount(any())).thenReturn(0L);
    }

    @Test
    void emptyTableFallsBackToStaticRegistry() {
        when(repository.selectList(any())).thenReturn(List.of());
        var rows = service.list();
        assertThat(rows).isNotEmpty();
        assertThat(rows).extracting(JobDefinitionService.JobDefView::jobCode)
                .contains("T-01", "T-23", "T-38", "T-REFUND-QUERY");
        assertThat(rows.size()).isEqualTo(
                com.pay.milipay.govern.domain.constant.JobRegistry.all().size());
    }

    @Test
    void newJobWithoutHandbookIsRejected() {
        // 验收要点 1：不填处置手册保存被拒
        assertThatThrownBy(() -> service.create(new JobDefinitionService.CreateCommand(
                "T-99", "测试任务", "MAINT", false, "SINGLE", "0 0 4 * * ?", 600, 0, 60,
                "ops", null, "u1", null, "u1", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("处置手册");
    }

    @Test
    void newJobWithHandbookIsCreated() {
        JobDefinitionService.JobDefView view = service.create(new JobDefinitionService.CreateCommand(
                "T-99", "测试任务", "MAINT", false, "SINGLE", "0 0 4 * * ?", 600, 0, 60,
                "ops", "/docs/ops/T-99.md", "u1", null, "u1", null));

        assertThat(view.jobCode()).isEqualTo("T-99");
        assertThat(view.status()).isEqualTo("ENABLED");
    }

    @Test
    void financialJobRequiresDualPerson() {
        // 验收要点 4（新建侧）：资金类单人新建被拒
        assertThatThrownBy(() -> service.create(new JobDefinitionService.CreateCommand(
                "T-99", "资金任务", "FUND", true, "CHANNEL", "0 10 1 * * ?", 600, 0, 60,
                "fund", "/docs/ops/T-99.md", "u1", null, "u1", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("双人");
    }

    @Test
    void financialJobWithDualPersonIsCreatedAsDisabled() {
        JobDefinitionService.JobDefView view = service.create(new JobDefinitionService.CreateCommand(
                "T-99", "资金任务", "FUND", true, "CHANNEL", "0 10 1 * * ?", 600, 0, 60,
                "fund", "/docs/ops/T-99.md", "u1", null, "u1", "u2"));

        // 资金类新建默认 DISABLED，须人工确认后再启用（§15.4.2「资金类任务须双人复核后才可启用」）
        assertThat(view.status()).isEqualTo("DISABLED");
    }

    @Test
    void editRejectsFinancialCronChangeWithoutApprovalNo() {
        JobDefinitionPO po = financialJob("T-01", null);
        when(repository.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service.edit(new JobDefinitionService.EditCommand(
                "T-01", "0 40 1 * * ?", null, null, null, null, null, null, "u1", "u2")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单号");
    }

    @Test
    void editAllowsNonFinancialCronChange() {
        JobDefinitionPO po = new JobDefinitionPO();
        po.jobCode = "T-28";
        po.category = "ALERT";
        po.financial = 0;
        po.cronExpr = "0 */5 * * * ?";
        po.version = 0;
        when(repository.selectOne(any())).thenReturn(po);

        JobDefinitionService.JobDefView view = service.edit(new JobDefinitionService.EditCommand(
                "T-28", "0 */10 * * * ?", 300, 1, 60, "ops2", "u9", null, "u1", null));
        assertThat(view.cronExpr()).isEqualTo("0 */10 * * * ?");
    }

    @Test
    void editCannotChangeFragmentDimension() {
        // 验收要点 2：分片参数变更需发版 —— EditCommand 刻意不接收 dimension 字段，
        // 此处验证编辑只动 cron/超时等白名单字段，维度保持原值。
        JobDefinitionPO po = new JobDefinitionPO();
        po.jobCode = "T-18";
        po.category = "TRADE";
        po.financial = 1;
        po.dimension = "MOD";
        po.cronExpr = "0 */5 * * * ?";
        po.version = 0;
        when(repository.selectOne(any())).thenReturn(po);

        service.edit(new JobDefinitionService.EditCommand("T-18", "0 */5 * * * ?", 900,
                null, null, null, null, "OP1", "u1", "u2"));

        assertThat(po.dimension).isEqualTo("MOD");
    }

    @Test
    void disableRejectsExclusiveDutyJob() {
        // 验收要点 3：停用唯一承担退款补偿的任务被拒
        JobDefinitionPO po = new JobDefinitionPO();
        po.jobCode = "T-REFUND-QUERY";
        po.exclusiveDuty = "REFUND_UNKNOWN";
        po.status = "ENABLED";
        when(repository.selectOne(any())).thenReturn(po);
        // 唯一承担者：count = 1
        when(repository.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.disable("T-REFUND-QUERY", "维护", "u1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无人处理");
    }

    @Test
    void disableAllowsWhenAlternativeExists() {
        JobDefinitionPO po = new JobDefinitionPO();
        po.jobCode = "T-REFUND-QUERY";
        po.exclusiveDuty = "REFUND_UNKNOWN";
        po.status = "ENABLED";
        when(repository.selectOne(any())).thenReturn(po);
        when(repository.selectCount(any())).thenReturn(2L);

        JobDefinitionService.JobDefView view = service.disable("T-REFUND-QUERY", "维护", "u1");
        assertThat(view.status()).isEqualTo("DISABLED");
    }

    @Test
    void copyDefaultsToDisabled() {
        JobDefinitionPO source = financialJob("T-01", null);
        when(repository.selectOne(any())).thenReturn(source);

        JobDefinitionService.JobDefView view = service.copy("T-01", "T-99", "副本", "u1");
        assertThat(view.status()).isEqualTo("DISABLED");
    }

    @Test
    void invalidCronIsRejected() {
        assertThatThrownBy(() -> service.create(new JobDefinitionService.CreateCommand(
                "T-99", "任务", "MAINT", false, "SINGLE", "not-a-cron", 600, 0, 60,
                "ops", "/docs/ops/T-99.md", "u1", null, "u1", null)))
                .isInstanceOf(BizException.class);
    }

    @Test
    void invalidDimensionIsRejected() {
        assertThatThrownBy(() -> service.create(new JobDefinitionService.CreateCommand(
                "T-99", "任务", "MAINT", false, "SHARDED_BY_NOTHING", "0 0 4 * * ?", 600, 0, 60,
                "ops", "/docs/ops/T-99.md", "u1", null, "u1", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("分片维度");
    }

    @Test
    void duplicateJobCodeIsRejected() {
        when(repository.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service.create(new JobDefinitionService.CreateCommand(
                "T-01", "重复", "FUND", false, "CHANNEL", "0 10 1 * * ?", 600, 0, 60,
                "fund", "/docs/ops/T-01.md", "u1", null, "u1", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已存在");
    }

    private static JobDefinitionPO financialJob(String code, String handbook) {
        JobDefinitionPO po = new JobDefinitionPO();
        po.jobCode = code;
        po.category = "FUND";
        po.financial = 1;
        po.dimension = "CHANNEL";
        po.cronExpr = "0 10 1 * * ?";
        po.handbookUrl = handbook == null ? "/docs/ops/" + code + ".md" : handbook;
        po.status = "ENABLED";
        po.version = 0;
        return po;
    }
}
