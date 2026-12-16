package com.pay.milipay.boot.security;

import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 权限码启动扫描（F-02 / P2-8，02/06 §4、03 §8.1 门禁 2）。
 *
 * <p>在全部单例就绪后扫描所有 {@link RestController}：只要映射路径落在
 * {@code /v1/admin/**}，方法或类上必须声明 {@link RequirePermission}，且权限码必须
 * 存在于 {@link PermissionCodes#ALL} 注册表。任一不满足即抛异常，应用启动失败。
 * 这样可以阻止"新管理接口忘带权限码"在运行时被 fail-open 放行。</p>
 */
@Component
public class PermissionStartupValidator implements SmartInitializingSingleton {

    private static final java.util.List<String> PROTECTED_PREFIXES =
            java.util.List.of("/v1/admin/", "/v1/partner/", "/v1/mch/", "/v1/dm/");

    private final ApplicationContext applicationContext;

    public PermissionStartupValidator(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterSingletonsInstantiated() {
        validate();
    }

    /** 可被测试直接调用的校验入口。 */
    public void validate() {
        Map<String, Object> controllers = applicationContext.getBeansWithAnnotation(RestController.class);
        List<String> violations = new ArrayList<>();
        for (Object controller : controllers.values()) {
            Class<?> type = org.springframework.aop.support.AopUtils.getTargetClass(controller);
            String[] classPaths = mappedPaths(AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class));
            RequirePermission classLevel = AnnotatedElementUtils.findMergedAnnotation(type,
                    RequirePermission.class);
            ReflectionUtils.doWithMethods(type, method -> {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method,
                        RequestMapping.class);
                if (mapping == null) {
                    return;
                }
                String[] methodPaths = mappedPaths(mapping);
                List<String> paths = join(classPaths, methodPaths);
                boolean protectedPath = paths.stream().anyMatch(pp -> PROTECTED_PREFIXES.stream()
                        .anyMatch(pp::startsWith));
                if (!protectedPath) {
                    return;
                }
                RequirePermission required = AnnotatedElementUtils.findMergedAnnotation(method,
                        RequirePermission.class);
                if (required == null) {
                    required = classLevel;
                }
                if (required == null) {
                    violations.add(type.getSimpleName() + "#" + method.getName()
                            + " -> " + paths + " 缺少 @RequirePermission");
                } else if (!PermissionCodes.ALL.contains(required.value())) {
                    violations.add(type.getSimpleName() + "#" + method.getName()
                            + " -> 未注册权限码 " + required.value());
                }
            });
        }
        if (!violations.isEmpty()) {
            throw new IllegalStateException("管理接口权限码校验失败（F-02 fail-closed）：\n  "
                    + String.join("\n  ", violations));
        }
    }

    private static List<String> join(String[] classPaths, String[] methodPaths) {
        if (classPaths.length == 0) {
            return Arrays.asList(methodPaths);
        }
        List<String> result = new ArrayList<>();
        for (String base : classPaths) {
            for (String path : methodPaths) {
                String prefix = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
                String suffix = path.startsWith("/") ? path : "/" + path;
                result.add(prefix + suffix);
            }
        }
        return result;
    }

    private static String[] mappedPaths(RequestMapping mapping) {
        if (mapping == null) {
            return new String[0];
        }
        String[] values = mapping.path().length > 0 ? mapping.path() : mapping.value();
        return values.length == 0 ? new String[]{""} : values;
    }
}
