package com.pay.milipay.boot.arch;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.access.archprobe.AccessDependsOnTradeProbe;
import com.pay.milipay.adapters.archprobe.AdapterDependsOnTradeProbe;
import com.pay.milipay.archprobe.TransactionalClassProbe;
import com.pay.milipay.archprobe.algorithm.FeeCalculator;
import com.pay.milipay.archprobe.controller.ProbeController;
import com.pay.milipay.archprobe.domain.DomainSpringProbe;
import com.pay.milipay.archprobe.mapper.ProbeMapper;
import com.pay.milipay.archprobe.service.impl.ProbeImpl;
import com.pay.milipay.archprobe.statemachine.ProbeStateMachine;
import com.pay.milipay.boot.arch.fixture.controller.ViolatingController;
import com.pay.milipay.boot.arch.fixture.export.CleanExportProbe;
import com.pay.milipay.boot.arch.fixture.export.StatusDisplayExportProbe;
import com.pay.milipay.boot.arch.fixture.repository.model.FakePo;
import com.pay.milipay.boot.arch.fixture.service.ApplyChannelStateProbe;
import com.pay.milipay.boot.arch.fixture.service.DelegatingStateService;
import com.pay.milipay.boot.arch.fixture.service.KeyTailRecordProbe;
import com.pay.milipay.boot.arch.fixture.service.MiddlewareConstructorProbe;
import com.pay.milipay.boot.arch.fixture.service.MiddlewareProviderProbe;
import com.pay.milipay.boot.arch.fixture.service.PersistenceCrudProbe;
import com.pay.milipay.boot.arch.fixture.service.SplitOrderProbe;
import com.pay.milipay.boot.arch.fixture.service.SwitchChannelStateProbe;
import com.pay.milipay.boot.arch.fixture.service.ViolatingStateService;
import com.pay.milipay.boot.probe.BootProbeTarget;
import com.pay.milipay.common.archprobe.CommonSpringProbe;
import com.pay.milipay.contracts.archprobe.ContractsSpringBeanProbe;
import com.pay.milipay.kernel.archprobe.KernelImpureProbe;
import com.pay.milipay.kernel.archprobe.KernelMoneyProbe;
import com.pay.milipay.probea.CycleA;
import com.pay.milipay.probeb.CycleB;
import com.pay.milipay.route.repository.model.ProbePo;
import com.pay.milipay.trade.archprobe.AppProbe;
import com.pay.milipay.trade.archprobe.MainProbe;
import com.pay.milipay.trade.archprobe.MiddlewareProbe;
import com.pay.milipay.trade.archprobe.ModuleDecimalProbe;
import com.pay.milipay.trade.archprobe.ModuleMoneyProbe;
import com.pay.milipay.trade.archprobe.TradeDependsOnBootProbe;
import com.pay.milipay.trade.archprobe.TradeDependsOnImplProbe;
import com.pay.milipay.trade.archprobe.TradeDependsOnRouteProbe;
import com.pay.milipay.trade.archprobe.TradeProbe;
import com.pay.milipay.trade.common.ProbeInCommon;
import com.pay.milipay.trade.util.ProbeInUtil;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

/**
 * 规则自验证：每一条 {@link ArchitectureTest} 中的 ArchRule 都必须对“已知违规 fixture”报红。
 *
 * <p>背景：ArchUnit 1.3.0 下 {@code noMethods().that(...).should(自定义条件)} 会把条件反转成
 * 恒真规则；只跑真实代码全绿无法证明规则生效。本测试对每条规则导入独立 fixture，
 * 断言 {@link ArchRule#check} 抛 {@link AssertionError}，证明规则非空且语义真实命中。
 *
 * <p>fixture 位于 {@code src/test}，主规则通过 {@code DoNotIncludeTests} 排除，不污染真实分析。
 * fixture 中 {@code @Component}/{@code @SpringBootApplication} 均带 {@code arch.probe.enabled=true}
 * 条件，避免被 {@code @SpringBootTest} 组件扫描注册。
 */
class ArchitectureRuleProbeTest {

    private static void assertViolated(ArchRule rule, Class<?>... fixtureTypes) {
        JavaClasses classes = new ClassFileImporter().importClasses(fixtureTypes);
        assertThatThrownBy(() -> rule.check(classes))
                .as("rule must report a violation for the deliberately violating fixture")
                .isInstanceOf(AssertionError.class);
    }

    /** 合法形态不得误伤：规则对合规 fixture 必须静默通过。 */
    private static void assertNotViolated(ArchRule rule, Class<?>... fixtureTypes) {
        JavaClasses classes = new ClassFileImporter().importClasses(fixtureTypes);
        assertThatCode(() -> rule.check(classes))
                .as("rule must not report a violation for the compliant fixture")
                .doesNotThrowAnyException();
    }

    // ---------- 非编号规则（架构硬约束） ----------

    @Test
    void contracts_must_not_depend_on_frameworks() {
        assertViolated(ArchitectureTest.contracts_must_not_depend_on_frameworks,
                ContractsSpringBeanProbe.class);
    }

    @Test
    void kernel_must_stay_pure() {
        assertViolated(ArchitectureTest.kernel_must_stay_pure, KernelImpureProbe.class);
    }

    @Test
    void no_module_may_depend_on_boot() {
        assertViolated(ArchitectureTest.no_module_may_depend_on_boot,
                TradeDependsOnBootProbe.class, BootProbeTarget.class);
    }

    @Test
    void package_slices_have_no_cycles() {
        assertViolated(ArchitectureTest.package_slices_have_no_cycles, CycleA.class, CycleB.class);
    }

    @Test
    void contracts_are_not_spring_beans() {
        assertViolated(ArchitectureTest.contracts_are_not_spring_beans, ContractsSpringBeanProbe.class);
    }

    // ---------- F10 §12.1 #1 ~ #18 ----------

    /** #1 业务模块不得依赖其他业务模块（fixture 为跨模块 Repository 模型，同时证明 #8）。 */
    @Test
    void f10_01_business_modules_do_not_depend_on_each_other() {
        assertViolated(ArchitectureTest.business_modules_do_not_depend_on_each_other,
                TradeDependsOnRouteProbe.class, ProbePo.class);
    }

    /** #8 pay-modules 不得跨模块引用 Mapper/Repository：由 #1 的跨模块依赖规则覆盖。 */
    @Test
    void f10_08_cross_module_repository_reference_is_blocked() {
        assertViolated(ArchitectureTest.business_modules_do_not_depend_on_each_other,
                TradeDependsOnRouteProbe.class, ProbePo.class);
    }

    @Test
    void f10_02_controller_must_not_depend_on_persistence() {
        assertViolated(ArchitectureTest.controller_must_not_depend_on_persistence,
                ProbeController.class, FakePo.class);
    }

    @Test
    void f10_03_domain_must_not_depend_on_frameworks() {
        assertViolated(ArchitectureTest.domain_must_not_depend_on_frameworks, DomainSpringProbe.class);
    }

    @Test
    void f10_04_modules_must_not_have_common_package() {
        assertViolated(ArchitectureTest.modules_must_not_have_common_package, ProbeInCommon.class);
    }

    @Test
    void f10_04_modules_must_not_have_util_package() {
        assertViolated(ArchitectureTest.modules_must_not_have_util_package, ProbeInUtil.class);
    }

    @Test
    void f10_05_controller_must_not_return_do() {
        assertViolated(ArchitectureTest.controller_must_not_return_do,
                ViolatingController.class, FakePo.class);
    }

    @Test
    void f10_06_common_must_not_depend_on_frameworks_or_modules() {
        assertViolated(ArchitectureTest.common_must_not_depend_on_frameworks_or_modules,
                CommonSpringProbe.class);
    }

    @Test
    void f10_07_adapters_must_not_depend_on_business_modules() {
        assertViolated(ArchitectureTest.adapters_must_not_depend_on_business_modules,
                AdapterDependsOnTradeProbe.class, TradeProbe.class);
    }

    @Test
    void f10_09_mapper_interfaces_must_not_use_annotation_sql() {
        assertViolated(ArchitectureTest.mapper_interfaces_must_not_use_annotation_sql, ProbeMapper.class);
    }

    @Test
    void f10_10_no_direct_module_impl_dependency() {
        assertViolated(ArchitectureTest.no_direct_module_impl_dependency,
                TradeDependsOnImplProbe.class, ProbeImpl.class);
    }

    @Test
    void f10_11_state_machines_only_in_domain_statemachine() {
        assertViolated(ArchitectureTest.state_machines_only_in_domain_statemachine, ProbeStateMachine.class);
    }

    @Test
    void f10_11_state_decision_helpers_only_in_domain_statemachine() {
        // 原逃逸形态：方法名不叫 channelStatus，只要是 ChannelState 入参 + ==/switch 状态字面量也必须报红。
        // 使用仅含该方法的独立 fixture，避免被同类 channelStatus 带红。
        assertViolated(ArchitectureTest.state_decision_helpers_only_in_domain_statemachine,
                ApplyChannelStateProbe.class);
    }

    @Test
    void f10_11_enum_switch_state_decision_is_caught() {
        assertViolated(ArchitectureTest.state_decision_helpers_only_in_domain_statemachine,
                SwitchChannelStateProbe.class);
    }

    @Test
    void f10_11_channel_status_named_mapping_is_caught() {
        assertViolated(ArchitectureTest.state_decision_helpers_only_in_domain_statemachine,
                ViolatingStateService.class);
    }

    @Test
    void f10_11_delegating_to_statemachine_is_allowed() {
        // 合法形态：仅转调 statemachine，不读取 ChannelState 枚举常量，不得误伤。
        assertNotViolated(ArchitectureTest.state_decision_helpers_only_in_domain_statemachine,
                DelegatingStateService.class);
    }

    @Test
    void f10_12_transactional_only_in_service_impl() {
        assertViolated(ArchitectureTest.transactional_only_in_service_impl,
                ProbeController.class, FakePo.class);
    }

    @Test
    void f10_12_transactional_classes_only_in_service_impl() {
        assertViolated(ArchitectureTest.transactional_classes_only_in_service_impl,
                TransactionalClassProbe.class);
    }

    @Test
    void f10_13_no_double_money_fields_in_kernel() {
        assertViolated(ArchitectureTest.no_double_money_fields_in_kernel, KernelMoneyProbe.class);
    }

    @Test
    void f10_13_no_float_money_fields_in_kernel() {
        assertViolated(ArchitectureTest.no_float_money_fields_in_kernel, KernelMoneyProbe.class);
    }

    @Test
    void f10_13_no_decimal_money_fields_in_kernel() {
        assertViolated(ArchitectureTest.no_decimal_money_fields_in_kernel, KernelMoneyProbe.class);
    }

    @Test
    void f10_13_no_double_money_fields_in_modules() {
        assertViolated(ArchitectureTest.no_double_money_fields_in_modules, ModuleMoneyProbe.class);
    }

    @Test
    void f10_13_no_float_money_fields_in_modules() {
        assertViolated(ArchitectureTest.no_float_money_fields_in_modules, ModuleMoneyProbe.class);
    }

    @Test
    void f10_13_no_decimal_money_fields_in_modules() {
        assertViolated(ArchitectureTest.no_decimal_money_fields_in_modules, ModuleDecimalProbe.class);
    }

    @Test
    void f10_14_middleware_clients_only_in_configuration() {
        assertViolated(ArchitectureTest.middleware_clients_only_in_configuration, MiddlewareProbe.class);
    }

    @Test
    void f10_14_middleware_client_wrapped_in_object_provider() {
        assertViolated(ArchitectureTest.middleware_clients_only_in_configuration, MiddlewareProviderProbe.class);
    }

    @Test
    void f10_14_middleware_client_constructor_injected() {
        assertViolated(ArchitectureTest.middleware_clients_not_constructor_injected_outside_configuration,
                MiddlewareConstructorProbe.class);
    }

    @Test
    void f10_15_modules_must_not_have_spring_boot_application() {
        assertViolated(ArchitectureTest.modules_must_not_have_spring_boot_application, AppProbe.class);
    }

    @Test
    void f10_15_modules_must_not_declare_main_method() {
        assertViolated(ArchitectureTest.modules_must_not_declare_main_method, MainProbe.class);
    }

    @Test
    void f10_15_access_must_not_depend_on_business_modules() {
        assertViolated(ArchitectureTest.access_must_not_depend_on_business_modules,
                AccessDependsOnTradeProbe.class, TradeProbe.class);
    }

    @Test
    void f10_17_kernel_algorithms_not_reimplemented() {
        assertViolated(ArchitectureTest.kernel_algorithms_not_reimplemented, FeeCalculator.class);
    }

    @Test
    void f10_18_tail_allocation_only_in_kernel() {
        assertViolated(ArchitectureTest.tail_allocation_only_in_kernel, ViolatingStateService.class);
    }

    @Test
    void f10_18_pure_split_keyword_is_caught() {
        // 独立 fixture 只含 splitOrder()，确保命中来自 split 单关键字而非同类 splitTail。
        assertViolated(ArchitectureTest.tail_allocation_only_in_kernel, SplitOrderProbe.class);
    }

    @Test
    void f10_18_persistence_crud_split_naming_is_allowed() {
        assertNotViolated(ArchitectureTest.tail_allocation_only_in_kernel, PersistenceCrudProbe.class);
    }

    @Test
    void f10_18_record_component_accessor_is_allowed() {
        assertNotViolated(ArchitectureTest.tail_allocation_only_in_kernel, KeyTailRecordProbe.class);
    }

    // ---------- S12 / §11.6 字段门禁 ----------

    @Test
    void s12_recon_and_export_code_must_not_reference_status_display() {
        assertViolated(ArchitectureTest.recon_and_export_code_must_not_reference_status_display,
                StatusDisplayExportProbe.class);
    }

    @Test
    void s12_export_code_without_status_display_is_allowed() {
        assertNotViolated(ArchitectureTest.recon_and_export_code_must_not_reference_status_display,
                CleanExportProbe.class);
    }
}
