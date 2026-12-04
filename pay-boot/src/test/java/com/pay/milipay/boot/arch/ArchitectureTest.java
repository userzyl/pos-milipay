package com.pay.milipay.boot.arch;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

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
                    "com.pay.milipay.contracts..", "com.pay.milipay.boot..");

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
}
