package com.pay.milipay.boot.arch;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.constructors;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.math.BigDecimal;
import java.util.Set;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Delete;

@AnalyzeClasses(packages = "com.pay.milipay", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule contracts_must_not_depend_on_frameworks = noClasses()
            .that().resideInAPackage("com.pay.milipay.contracts..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..", "org.apache.ibatis..", "com.baomidou..");

    @ArchTest
    static final ArchRule kernel_must_stay_pure = noClasses()
            .that().resideInAPackage("com.pay.milipay.kernel..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..", "org.apache.ibatis..", "com.baomidou..",
                    "org.springframework.data.redis..", "org.apache.rocketmq..",
                    "java.net.http..", "com.pay.milipay.contracts..", "com.pay.milipay.boot..");

    @ArchTest
    static final ArchRule no_module_may_depend_on_boot = noClasses()
            .that().resideOutsideOfPackage("com.pay.milipay.boot..")
            .should().dependOnClassesThat().resideInAPackage("com.pay.milipay.boot..");

    @ArchTest
    static final ArchRule package_slices_have_no_cycles = com.tngtech.archunit.library.dependencies.SlicesRuleDefinition
            .slices().matching("com.pay.milipay.(*)..")
            .should().beFreeOfCycles();

    @ArchTest
    static final ArchRule no_double_money_fields_in_kernel = noFields()
            .that().areDeclaredInClassesThat().resideInAPackage("com.pay.milipay.kernel..")
            .should().haveRawType(double.class);

    @ArchTest
    static final ArchRule no_float_money_fields_in_kernel = noFields()
            .that().areDeclaredInClassesThat().resideInAPackage("com.pay.milipay.kernel..")
            .should().haveRawType(float.class);

    @ArchTest
    static final ArchRule no_decimal_money_fields_in_kernel = noFields()
            .that().areDeclaredInClassesThat().resideInAPackage("com.pay.milipay.kernel..")
            .should().haveRawType(BigDecimal.class);

    @ArchTest
    static final ArchRule contracts_are_not_spring_beans = noClasses()
            .that().resideInAPackage("com.pay.milipay.contracts..")
            .should().beAnnotatedWith(Component.class);

    // F10 §12.1 #1：业务模块之间不得依赖彼此的实现（只允许 contracts / shared 库）。
    private static final Set<String> BUSINESS_MODULES = Set.of(
            "identity", "channel", "merchant", "route", "risk", "access",
            "trade", "reverse", "notify", "settle", "recon", "govern");

    private static final String[] BUSINESS_MODULE_PACKAGES = {
            "com.pay.milipay.identity..", "com.pay.milipay.channel..",
            "com.pay.milipay.merchant..", "com.pay.milipay.route..",
            "com.pay.milipay.risk..", "com.pay.milipay.access..",
            "com.pay.milipay.trade..", "com.pay.milipay.reverse..",
            "com.pay.milipay.notify..", "com.pay.milipay.settle..",
            "com.pay.milipay.recon..", "com.pay.milipay.govern.."
    };

    private static String moduleOf(String packageName) {
        String prefix = "com.pay.milipay.";
        if (packageName == null || !packageName.startsWith(prefix)) {
            return null;
        }
        String rest = packageName.substring(prefix.length());
        int dot = rest.indexOf('.');
        String first = dot < 0 ? rest : rest.substring(0, dot);
        return BUSINESS_MODULES.contains(first) ? first : null;
    }

    @ArchTest
    static final ArchRule business_modules_do_not_depend_on_each_other = classes()
            .that().resideInAPackage("com.pay.milipay..")
            .should(new ArchCondition<JavaClass>("depend only on own module and shared libraries") {
                @Override
                public void check(JavaClass item, ConditionEvents events) {
                    String own = moduleOf(item.getPackageName());
                    if (own == null) {
                        return;
                    }
                    for (Dependency edge : item.getDirectDependenciesFromSelf()) {
                        JavaClass target = edge.getTargetClass();
                        String dependency = moduleOf(target.getPackageName());
                        if (dependency != null && !dependency.equals(own)) {
                            events.add(SimpleConditionEvent.violated(item,
                                    item.getName() + " depends on other module " + target.getName()));
                        }
                    }
                }
            });


    // F10 §12.1 #2：Controller 不得依赖 repository / mapper / repository.impl。
    @ArchTest
    static final ArchRule controller_must_not_depend_on_persistence = noClasses()
            .that().resideInAPackage("com.pay.milipay..controller..")
            .and().haveSimpleNameEndingWith("Controller")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.pay.milipay..repository..", "com.pay.milipay..mapper..",
                    "com.pay.milipay..repository.impl..");

    // F10 §12.1 #9：Mapper 接口不得使用注解 SQL；pay-access 接入层持久化例外见 F10 §3.2。
    @ArchTest
    static final ArchRule mapper_interfaces_must_not_use_annotation_sql = classes()
            .that().resideInAPackage("com.pay.milipay..mapper..")
            .and().resideOutsideOfPackage("com.pay.milipay.access..")
            .should(new ArchCondition<JavaClass>("not use annotation SQL in mapper interfaces") {
                @Override
                public void check(JavaClass item, ConditionEvents events) {
                    for (JavaMethod method : item.getMethods()) {
                        if (method.isAnnotatedWith(Select.class) || method.isAnnotatedWith(Insert.class)
                                || method.isAnnotatedWith(Update.class) || method.isAnnotatedWith(Delete.class)) {
                            events.add(SimpleConditionEvent.violated(method,
                                    method.getFullName() + " uses annotation SQL"));
                        }
                    }
                }
            });

    // F10 §12.1 #11：状态机与状态决策只能在 domain/statemachine。
    // 判定口径（字节码引用，不依赖方法名）：service/impl 内“以 ChannelState 为入参”且
    // 读取 ChannelState 枚举常量（==/equals）或 enum switch 合成映射（$SwitchMap$...ChannelState）
    // 即视为状态决策；仅转调 statemachine、不读取枚举常量的方法不算，避免误伤。
    private static final String CHANNEL_STATE_TYPE = "com.pay.milipay.kernel.channel.ChannelState";

    private static boolean isServiceLike(JavaClass owner) {
        String pkg = owner.getPackageName();
        String name = owner.getSimpleName();
        return pkg.contains(".service") || name.endsWith("Service") || name.endsWith("ServiceImpl");
    }

    private static boolean referencesChannelStateConstants(JavaMethod method) {
        for (com.tngtech.archunit.core.domain.JavaFieldAccess access : method.getFieldAccesses()) {
            if (CHANNEL_STATE_TYPE.equals(access.getTarget().getOwner().getName())) {
                return true;
            }
            // javac 的 enum switch 通过合成映射表实现：$SwitchMap$...$ChannelState
            if (access.getTarget().getName().startsWith("$SwitchMap$")
                    && access.getTarget().getName().contains("ChannelState")) {
                return true;
            }
        }
        // enum switch 还会调用 ChannelState.ordinal()；name()/values() 等合法用法不在此列。
        for (com.tngtech.archunit.core.domain.JavaAccess<?> access : method.getAccessesFromSelf()) {
            if (CHANNEL_STATE_TYPE.equals(access.getTargetOwner().getName())
                    && "ordinal".equals(access.getTarget().getName())) {
                return true;
            }
        }
        return false;
    }

    @ArchTest
    static final ArchRule state_machines_only_in_domain_statemachine = noClasses()
            .that().resideOutsideOfPackage("com.pay.milipay..domain.statemachine..")
            .should().haveSimpleNameEndingWith("StateMachine");

    @ArchTest
    static final ArchRule state_decision_helpers_only_in_domain_statemachine = methods()
            .that().areDeclaredInClassesThat().resideOutsideOfPackage(
                    "com.pay.milipay..domain.statemachine..")
            .should(new ArchCondition<JavaMethod>("not implement state decisions outside statemachine") {
                @Override
                public void check(JavaMethod method, ConditionEvents events) {
                    boolean takesChannelState = method.getRawParameterTypes().stream()
                            .anyMatch(type -> CHANNEL_STATE_TYPE.equals(type.getName()));
                    if (takesChannelState && isServiceLike(method.getOwner())
                            && referencesChannelStateConstants(method)) {
                        events.add(SimpleConditionEvent.violated(method,
                                method.getFullName() + " implements a state decision outside statemachine"));
                    }
                }
            });

    // F10 §12.1 #12：事务注解只能出现在 service/impl；access 接入层持久化例外见 F10 §3.2。
    @ArchTest
    static final ArchRule transactional_only_in_service_impl = noMethods()
            .that().areDeclaredInClassesThat().resideOutsideOfPackage(
                    "com.pay.milipay..service.impl..")
            .and().areDeclaredInClassesThat().resideOutsideOfPackage("com.pay.milipay.access..")
            .should().beAnnotatedWith(Transactional.class);

    @ArchTest
    static final ArchRule transactional_classes_only_in_service_impl = noClasses()
            .that().resideOutsideOfPackage("com.pay.milipay..service.impl..")
            .and().resideOutsideOfPackage("com.pay.milipay.access..")
            .should().beAnnotatedWith(Transactional.class);

    // F10 §12.1 #3：domain 不得依赖 Spring / MyBatis / HTTP / Mapper。
    @ArchTest
    static final ArchRule domain_must_not_depend_on_frameworks = noClasses()
            .that().resideInAPackage("com.pay.milipay..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..", "org.apache.ibatis..", "com.baomidou..",
                    "jakarta.servlet..");

    // F10 §12.1 #4：业务模块不得出现 common / util 包。
    @ArchTest
    static final ArchRule modules_must_not_have_common_package = noClasses()
            .that().resideInAnyPackage(BUSINESS_MODULE_PACKAGES)
            .should().resideInAPackage("..common..");

    @ArchTest
    static final ArchRule modules_must_not_have_util_package = noClasses()
            .that().resideInAnyPackage(BUSINESS_MODULE_PACKAGES)
            .should().resideInAPackage("..util..");

    // F10 §12.1 #15：业务模块不得有启动类或 main 方法；access 不得依赖业务模块实现。
    @ArchTest
    static final ArchRule modules_must_not_have_spring_boot_application = noClasses()
            .that().resideInAnyPackage(BUSINESS_MODULE_PACKAGES)
            .should().beAnnotatedWith(SpringBootApplication.class);

    @ArchTest
    static final ArchRule modules_must_not_declare_main_method = classes()
            .that().resideInAnyPackage(BUSINESS_MODULE_PACKAGES)
            .should(new ArchCondition<JavaClass>("not declare a main method") {
                @Override
                public void check(JavaClass item, ConditionEvents events) {
                    if (item.tryGetMethod("main", String[].class).isPresent()) {
                        events.add(SimpleConditionEvent.violated(item,
                                item.getName() + " declares main()"));
                    }
                }
            });

    @ArchTest
    static final ArchRule access_must_not_depend_on_business_modules = noClasses()
            .that().resideInAPackage("com.pay.milipay.access..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.pay.milipay.identity..", "com.pay.milipay.channel..",
                    "com.pay.milipay.merchant..", "com.pay.milipay.route..",
                    "com.pay.milipay.risk..", "com.pay.milipay.trade..",
                    "com.pay.milipay.reverse..", "com.pay.milipay.notify..",
                    "com.pay.milipay.settle..", "com.pay.milipay.recon..",
                    "com.pay.milipay.govern..");

    // F10 §12.1 #5：Controller 返回类型不得包含 DO（repository.model）。
    @ArchTest
    static final ArchRule controller_must_not_return_do = methods()
            .that().areDeclaredInClassesThat().resideInAPackage("com.pay.milipay..controller..")
            .should(new ArchCondition<JavaMethod>("not return a DO type") {
                @Override
                public void check(JavaMethod method, ConditionEvents events) {
                    if (mentionsDo(method.getReturnType())) {
                        events.add(SimpleConditionEvent.violated(method,
                                method.getFullName() + " returns a repository.model DO"));
                    }
                }
            });

    private static java.util.Set<String> tokens(String name) {
        return java.util.Arrays.stream(name.split("(?=[A-Z])"))
                .map(token -> token.toLowerCase(java.util.Locale.ROOT))
                .collect(java.util.stream.Collectors.toSet());
    }

    private static boolean mentionsDo(JavaType type) {
        for (JavaClass raw : type.getAllInvolvedRawTypes()) {
            String pkg = raw.getPackageName();
            if (pkg.startsWith("com.pay.milipay.") && pkg.contains(".repository.model")) {
                return true;
            }
        }
        return false;
    }

    // F10 §12.1 #6：pay-common 不得依赖框架与业务模块。
    @ArchTest
    static final ArchRule common_must_not_depend_on_frameworks_or_modules = noClasses()
            .that().resideInAPackage("com.pay.milipay.common..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..", "org.apache.ibatis..", "com.baomidou..",
                    "org.springframework.data.redis..", "org.apache.rocketmq..",
                    "com.pay.milipay.identity..", "com.pay.milipay.channel..",
                    "com.pay.milipay.merchant..", "com.pay.milipay.route..",
                    "com.pay.milipay.risk..", "com.pay.milipay.access..",
                    "com.pay.milipay.trade..", "com.pay.milipay.reverse..",
                    "com.pay.milipay.notify..", "com.pay.milipay.settle..",
                    "com.pay.milipay.recon..", "com.pay.milipay.govern..");

    // F10 §12.1 #7：适配器不得依赖业务模块。
    @ArchTest
    static final ArchRule adapters_must_not_depend_on_business_modules = noClasses()
            .that().resideInAPackage("com.pay.milipay.adapters..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.pay.milipay.identity..", "com.pay.milipay.channel..",
                    "com.pay.milipay.merchant..", "com.pay.milipay.route..",
                    "com.pay.milipay.risk..", "com.pay.milipay.access..",
                    "com.pay.milipay.trade..", "com.pay.milipay.reverse..",
                    "com.pay.milipay.notify..", "com.pay.milipay.settle..",
                    "com.pay.milipay.recon..", "com.pay.milipay.govern..");

    // F10 §12.1 #10：跨模块同步只能依赖契约；不得直连他模块 service.impl / repository.impl。
    @ArchTest
    static final ArchRule no_direct_module_impl_dependency = noClasses()
            .that().resideInAnyPackage(BUSINESS_MODULE_PACKAGES)
            .and().resideOutsideOfPackage("com.pay.milipay..service.impl..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.pay.milipay..service.impl..");

    // F10 §12.1 #13：业务模块金额字段不得使用 double / float。
    @ArchTest
    static final ArchRule no_double_money_fields_in_modules = noFields()
            .that().areDeclaredInClassesThat().resideInAnyPackage(BUSINESS_MODULE_PACKAGES)
            .should().haveRawType(double.class);

    @ArchTest
    static final ArchRule no_float_money_fields_in_modules = noFields()
            .that().areDeclaredInClassesThat().resideInAnyPackage(BUSINESS_MODULE_PACKAGES)
            .should().haveRawType(float.class);

    // F10 §12.1 #13：模块金额字段同样不得 BigDecimal。
    // 显式例外：渠道/号源健康度是比率（DB DECIMAL），不是金额；只放行以下 5 个字段，
    // 新增例外必须在本表登记并说明"非金额用途"。
    private static final Set<String> DECIMAL_RATIO_FIELDS = Set.of(
            "com.pay.milipay.channel.controller.dto.SourceHealthVo.successRate",
            "com.pay.milipay.channel.controller.dto.SourceHealthVo.unknownRatio",
            "com.pay.milipay.channel.repository.model.SourceHealthPO.successRate",
            "com.pay.milipay.channel.repository.model.SourceHealthPO.unknownRatio",
            "com.pay.milipay.channel.repository.model.SourcePO.successRate");

    @ArchTest
    static final ArchRule no_decimal_money_fields_in_modules = fields()
            .that().areDeclaredInClassesThat().resideInAnyPackage(BUSINESS_MODULE_PACKAGES)
            .and().haveRawType(BigDecimal.class)
            .should(new ArchCondition<JavaField>("not use BigDecimal for money fields") {
                @Override
                public void check(JavaField field, ConditionEvents events) {
                    String id = field.getOwner().getName() + "." + field.getName();
                    if (!DECIMAL_RATIO_FIELDS.contains(id)) {
                        events.add(SimpleConditionEvent.violated(field,
                                field.getFullName() + " uses BigDecimal (money must be long fen)"));
                    }
                }
            });

    // F10 §12.1 #14：中间件客户端只能在 @Configuration 中注入。
    // 必须用正向 fields()/constructors()：no* + 自定义条件在 ArchUnit 1.3.0 会被反转成空规则。
    private static final Set<String> MIDDLEWARE_CLIENT_TYPES = Set.of(
            "org.springframework.data.redis.core.StringRedisTemplate",
            "org.springframework.data.redis.core.RedisTemplate",
            "org.apache.rocketmq.spring.core.RocketMQTemplate",
            "org.springframework.kafka.core.KafkaTemplate",
            "org.springframework.web.client.RestTemplate",
            "org.springframework.web.reactive.function.client.WebClient");

    // 类型或泛型实参中出现中间件客户端都算：覆盖 ObjectProvider<StringRedisTemplate> 这类包装。
    private static boolean involvesMiddlewareClient(JavaType type) {
        for (JavaClass involved : type.getAllInvolvedRawTypes()) {
            if (MIDDLEWARE_CLIENT_TYPES.contains(involved.getName())) {
                return true;
            }
        }
        return false;
    }

    @ArchTest
    static final ArchRule middleware_clients_only_in_configuration = fields()
            .that().areDeclaredInClassesThat().areNotAnnotatedWith(
                    org.springframework.context.annotation.Configuration.class)
            .should(new ArchCondition<JavaField>("not hold a middleware client outside @Configuration") {
                @Override
                public void check(JavaField field, ConditionEvents events) {
                    if (involvesMiddlewareClient(field.getType())) {
                        events.add(SimpleConditionEvent.violated(field,
                                field.getFullName() + " directly holds a middleware client"));
                    }
                }
            });

    // F10 §12.1 #14（构造器半边）：非 @Configuration 类不得通过构造器直接注入中间件客户端，
    // 防止“只存本地变量/包装进 ObjectProvider”绕过字段检查。
    @ArchTest
    static final ArchRule middleware_clients_not_constructor_injected_outside_configuration = constructors()
            .that().areDeclaredInClassesThat().areNotAnnotatedWith(
                    org.springframework.context.annotation.Configuration.class)
            .should(new ArchCondition<JavaConstructor>("not inject a middleware client outside @Configuration") {
                @Override
                public void check(JavaConstructor constructor, ConditionEvents events) {
                    for (JavaType parameter : constructor.getParameterTypes()) {
                        if (involvesMiddlewareClient(parameter)) {
                            events.add(SimpleConditionEvent.violated(constructor,
                                    constructor.getFullName() + " injects a middleware client outside @Configuration"));
                            return;
                        }
                    }
                }
            });

    // F10 §12.1 #17：核心算法不得在 kernel 之外重复实现（类名扫描）。
    @ArchTest
    static final ArchRule kernel_algorithms_not_reimplemented = classes()
            .that().resideOutsideOfPackage("com.pay.milipay.kernel..")
            .should(new ArchCondition<JavaClass>("not reimplement kernel algorithm classes") {
                @Override
                public void check(JavaClass item, ConditionEvents events) {
                    String name = item.getSimpleName();
                    String pkg = item.getPackageName().toLowerCase();
                    boolean kernelAlgorithmName = name.equals("FeeCalculator") || name.equals("SplitAllocator")
                            || name.equals("LimitResolver") || name.equals("Rounding");
                    boolean algorithmPackage = pkg.contains(".fee") || pkg.contains(".split")
                            || pkg.contains(".limit") || pkg.contains(".round");
                    boolean algorithmType = name.contains("Calculator") || name.contains("Allocator")
                            || name.contains("Rounding") || name.contains("Splitter")
                            || name.contains("LimitResolver");
                    if (kernelAlgorithmName || (algorithmPackage && algorithmType)) {
                        events.add(SimpleConditionEvent.violated(item,
                                item.getName() + " reimplements a pay-kernel algorithm"));
                    }
                }
            });

    // F10 §12.1 #18：尾差分配不得在 kernel 之外自行实现（方法名关键字扫描）。
    // 口径：split/alloc/allocate/allocation/tail 任一 token 命中即告警。
    // 仅三类精确豁免，均在本处显式登记：
    //   1) record 组件访问器（编译器生成、零参同名字段，如 keyTail()），不是算法；
    //   2) 持久化 CRUD 前缀（select/delete/...）开头的分账单存取方法（如 selectSplitOrders），
    //      命中的 split 是表/实体名词，不是尾差分配实现；
    //   3) pay-adapters 的 split/splitReverse 是渠道分账 API 端口（F10 #18 只约束业务模块），
    //      不参与尾差分配计算。
    private static final Set<String> PERSISTENCE_CRUD_PREFIXES = Set.of(
            "select", "delete", "insert", "update", "upsert", "count",
            "exists", "find", "list", "page", "query", "get");

    private static boolean startsWithPersistenceCrudPrefix(String name) {
        return PERSISTENCE_CRUD_PREFIXES.stream().anyMatch(name::startsWith);
    }

    private static boolean isExternalAdapterPort(JavaClass owner) {
        return owner.getPackageName().startsWith("com.pay.milipay.adapters.");
    }

    @ArchTest
    static final ArchRule tail_allocation_only_in_kernel = methods()
            .that().areDeclaredInClassesThat().resideOutsideOfPackage("com.pay.milipay.kernel..")
            .should(new ArchCondition<JavaMethod>("not implement tail allocation outside kernel") {
                @Override
                public void check(JavaMethod method, ConditionEvents events) {
                    if (method.getOwner().isRecord()
                            && method.getRawParameterTypes().isEmpty()
                            && method.getOwner().tryGetField(method.getName()).isPresent()) {
                        return;
                    }
                    if (startsWithPersistenceCrudPrefix(method.getName())
                            || isExternalAdapterPort(method.getOwner())) {
                        return;
                    }
                    java.util.Set<String> tokens = tokens(method.getName());
                    boolean hit = tokens.contains("tail") || tokens.contains("alloc")
                            || tokens.contains("allocate") || tokens.contains("allocation")
                            || tokens.contains("split");
                    if (hit) {
                        events.add(SimpleConditionEvent.violated(method,
                                method.getFullName() + " implements tail/allocation logic"));
                    }
                }
            });

    // S12 / §11.6：对账口径单一——对账/导出代码不得引用 status_display（字段门禁）。
    // 受限集合 = pay-recon 模块 + pay-common export 包 + 各模块 Export 类（类名含 Export）。
    // 引用口径（字节码级）：本类声明名为 statusDisplay / status_display 的字段或方法，
    // 或访问（字段读/写、方法调用）目标成员名为 statusDisplay / status_display。
    // 页面 VO（trade/merchant/reverse/settle 的 controller.dto 等）不在受限集合内，不受影响。
    // 注意：本项目 ArchUnit 1.3.0 下 no* + 自定义 should 条件会被反转，必须用正向
    // classes().that(...).should(...)（见 middleware 规则的注释）。
    private static boolean isDisplayName(String name) {
        return "statusDisplay".equals(name) || "status_display".equals(name);
    }

    private static boolean isReconOrExportCode(JavaClass item) {
        String pkg = item.getPackageName();
        // 页面展示 VO 允许 status_display（S10）；门禁只约束对账/导出逻辑本身。
        if (pkg.contains(".controller.dto")) {
            return false;
        }
        return pkg.startsWith("com.pay.milipay.recon.")
                || pkg.startsWith("com.pay.milipay.common.export.")
                || item.getSimpleName().contains("Export");
    }

    private static final DescribedPredicate<JavaClass> RECON_OR_EXPORT_CODE =
            new DescribedPredicate<JavaClass>("pay-recon or export code") {
                @Override
                public boolean test(JavaClass input) {
                    return isReconOrExportCode(input);
                }
            };

    @ArchTest
    static final ArchRule recon_and_export_code_must_not_reference_status_display = classes()
            .that(RECON_OR_EXPORT_CODE)
            .should(new ArchCondition<JavaClass>("not reference status_display/statusDisplay") {
                @Override
                public void check(JavaClass item, ConditionEvents events) {
                    for (JavaField field : item.getFields()) {
                        if (isDisplayName(field.getName())) {
                            events.add(SimpleConditionEvent.violated(field,
                                    field.getFullName() + " declares status_display"));
                        }
                    }
                    for (JavaMethod method : item.getMethods()) {
                        if (isDisplayName(method.getName())) {
                            events.add(SimpleConditionEvent.violated(method,
                                    method.getFullName() + " exposes status_display"));
                        }
                        for (com.tngtech.archunit.core.domain.JavaFieldAccess access
                                : method.getFieldAccesses()) {
                            if (isDisplayName(access.getTarget().getName())) {
                                events.add(SimpleConditionEvent.violated(method,
                                        method.getFullName() + " accesses "
                                                + access.getTarget().getFullName()));
                            }
                        }
                        for (com.tngtech.archunit.core.domain.JavaMethodCall access
                                : method.getMethodCallsFromSelf()) {
                            if (isDisplayName(access.getTarget().getName())) {
                                events.add(SimpleConditionEvent.violated(method,
                                        method.getFullName() + " calls "
                                                + access.getTarget().getFullName()));
                            }
                        }
                    }
                }
            });
}
