package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.contracts.identity.PermissionCodes;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * F-02 / P1-1 / P2-8：权限码三方快照门禁（注解 ↔ OpenAPI ↔ 权限码注册迁移）。
 *
 * <p>不启动 Spring 容器：直接扫描 Controller 类，保证 CI 中无数据库也能拦住
 * "管理接口漏码"和"注解用了未注册的码"。</p>
 */
class PermissionCoverageTest {

    @Test
    void every_admin_endpoint_declares_a_registered_permission_code() {
        Set<String> missingAnnotation = new TreeSet<>();
        Set<String> unregistered = new TreeSet<>();
        for (Class<?> type : controllerClasses()) {
            RequirePermission classLevel = AnnotatedElementUtils.findMergedAnnotation(type,
                    RequirePermission.class);
            ReflectionUtils.doWithMethods(type, method -> {
                if (!isAdminMapping(type, method)) {
                    return;
                }
                RequirePermission required = AnnotatedElementUtils.findMergedAnnotation(method,
                        RequirePermission.class);
                if (required == null) {
                    required = classLevel;
                }
                if (required == null) {
                    missingAnnotation.add(type.getSimpleName() + "#" + method.getName());
                } else if (!PermissionCodes.ALL.contains(required.value())) {
                    unregistered.add(type.getSimpleName() + "#" + method.getName() + "="
                            + required.value());
                }
            });
        }
        assertThat(missingAnnotation).as("管理接口必须声明 @RequirePermission").isEmpty();
        assertThat(unregistered).as("注解权限码必须在 PermissionCodes 注册").isEmpty();
    }

    @Test
    void every_admin_endpoint_has_a_unique_permission_code() {
        java.util.Map<String, String> codeToEndpoint = new java.util.HashMap<>();
        List<String> duplicates = new ArrayList<>();
        for (Class<?> type : controllerClasses()) {
            RequirePermission classLevel = AnnotatedElementUtils.findMergedAnnotation(type,
                    RequirePermission.class);
            ReflectionUtils.doWithMethods(type, method -> {
                if (!isAdminMapping(type, method)) {
                    return;
                }
                RequirePermission required = AnnotatedElementUtils.findMergedAnnotation(method,
                        RequirePermission.class);
                if (required == null) {
                    required = classLevel;
                }
                if (required == null) {
                    return;
                }
                String endpoint = type.getSimpleName() + "#" + method.getName();
                String previous = codeToEndpoint.putIfAbsent(required.value(), endpoint);
                if (previous != null && !previous.equals(endpoint)) {
                    duplicates.add(required.value() + " -> " + previous + " / " + endpoint);
                }
            });
        }
        assertThat(duplicates).as("一个权限码只能对应一个管理接口（N-P2-6）").isEmpty();
    }

    @Test
    void every_code_used_by_controllers_is_registered_in_flyway() throws IOException {
        Set<String> used = new TreeSet<>();
        for (Class<?> type : controllerClasses()) {
            RequirePermission classLevel = AnnotatedElementUtils.findMergedAnnotation(type,
                    RequirePermission.class);
            if (classLevel != null) {
                used.add(classLevel.value());
            }
            ReflectionUtils.doWithMethods(type, method -> {
                RequirePermission required = AnnotatedElementUtils.findMergedAnnotation(method,
                        RequirePermission.class);
                if (required != null) {
                    used.add(required.value());
                }
            });
        }
        String sql = permissionMigrations();
        List<String> notInMigration = new ArrayList<>();
        for (String code : used) {
            if (!sql.contains("'" + code + "'")) {
                notInMigration.add(code);
            }
        }
        assertThat(notInMigration).as("控制器使用的权限码必须在 Flyway 迁移中注册").isEmpty();
    }

    @Test
    void every_controller_code_is_granted_to_admin_in_flyway() throws IOException {
        Set<String> used = new TreeSet<>();
        for (Class<?> type : controllerClasses()) {
            RequirePermission classLevel = AnnotatedElementUtils.findMergedAnnotation(type,
                    RequirePermission.class);
            if (classLevel != null) {
                used.add(classLevel.value());
            }
            ReflectionUtils.doWithMethods(type, method -> {
                RequirePermission required = AnnotatedElementUtils.findMergedAnnotation(method,
                        RequirePermission.class);
                if (required != null) {
                    used.add(required.value());
                }
            });
        }
        Set<String> granted = grantedCodes();
        List<String> missing = used.stream().filter(c -> !granted.contains(c)).toList();
        assertThat(missing).as("控制器使用的权限码必须授予内置 ADMIN").isEmpty();
    }

    private static Set<String> grantedCodes() throws IOException {
        Path dir = projectRoot().resolve("db/flyway/platform");
        Set<String> granted = new TreeSet<>();
        try (var files = Files.list(dir)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".sql")).toList()) {
                String sql = Files.readString(file);
                int index = sql.indexOf("role_permission");
                while (index >= 0) {
                    int end = sql.indexOf(';', index);
                    String block = sql.substring(index, end < 0 ? sql.length() : end);
                    for (var m : java.util.regex.Pattern.compile("'([a-z0-9.]+)'").matcher(block)
                            .results().toList()) {
                        granted.add(m.group(1));
                    }
                    index = sql.indexOf("role_permission", index + 1);
                }
            }
        }
        return granted;
    }

    private static boolean isAdminMapping(Class<?> type, Method method) {
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method,
                RequestMapping.class);
        if (mapping == null) {
            return false;
        }
        RequestMapping base = AnnotatedElementUtils.findMergedAnnotation(type,
                RequestMapping.class);
        String[] classPaths = base == null || (base.path().length == 0 && base.value().length == 0)
                ? new String[]{""}
                : (base.path().length > 0 ? base.path() : base.value());
        String[] methodPaths = mapping.path().length > 0 ? mapping.path() : mapping.value();
        for (String prefix : classPaths) {
            for (String path : methodPaths) {
                String full = (prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix)
                        + (path.startsWith("/") ? path : "/" + path);
                if (full.startsWith("/v1/admin/") || full.startsWith("/v1/partner/")
                        || full.startsWith("/v1/mch/") || full.startsWith("/v1/dm/")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<Class<?>> controllerClasses() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        List<Class<?>> classes = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("com.pay.milipay")) {
            try {
                classes.add(Class.forName(definition.getBeanClassName()));
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }
        return classes;
    }

    private static String permissionMigrations() throws IOException {
        Path dir = projectRoot().resolve("db/flyway/platform");
        StringBuilder sql = new StringBuilder();
        try (var files = Files.list(dir)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".sql")).toList()) {
                sql.append(Files.readString(file));
            }
        }
        return sql.toString();
    }

    private static Path projectRoot() {
        Path current = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (current != null && !Files.isDirectory(current.resolve("db/flyway/platform"))) {
            current = current.getParent();
        }
        if (current == null) {
            throw new IllegalStateException("无法定位项目根目录（db/flyway/platform）");
        }
        return current;
    }
}
