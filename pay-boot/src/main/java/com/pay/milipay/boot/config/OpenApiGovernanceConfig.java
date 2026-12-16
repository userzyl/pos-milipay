package com.pay.milipay.boot.config;

import com.pay.milipay.contracts.identity.RequirePermission;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;

/**
 * OpenAPI 治理标注（P2-14）：按真实路由语义补齐字段门禁所需扩展与统一错误响应。
 *
 * <p>管理接口的 {@code x-permission-code} 由 {@link #permissionCodeCustomizer()} 从
 * {@code @RequirePermission} 注解生成（不含手写假码）；身份/开放 API 族按路径标
 * INTERNAL，公开族标 PUBLIC。幂等按已实现语义（下单/退款/关单/分账 REQUIRED，
 * 查询 NATURAL，登录 SESSION）。错误响应为统一信封可能返回的 400/401/403/404/429/500。</p>
 */
@Configuration
public class OpenApiGovernanceConfig {

    @Bean
    public OpenApiCustomizer governanceCustomizer() {
        return openApi -> openApi.getPaths().forEach((path, item) ->
                item.readOperationsMap().forEach((method, operation) -> decorate(path, method.name(), operation)));
    }

    /**
     * 从方法/类上的 {@link RequirePermission} 生成真实权限码（P1-2）。
     * 管理接口缺注解时仍回退 INTERNAL，但启动扫描已保证该情况不会发生。
     */
    @Bean
    public OperationCustomizer permissionCodeCustomizer() {
        return (operation, handlerMethod) -> {
            operation.addExtension("x-permission-code", permissionCode(handlerMethod));
            return operation;
        };
    }

    private void decorate(String path, String method, Operation operation) {
        operation.addExtension("x-tenant-scope", tenantScope(path));
        operation.addExtension("x-idempotency", idempotency(path, method));
        operation.addExtension("x-audit-action", auditAction(path, method));

        addError(operation, "400", "参数或业务校验失败");
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            // 写操作可能触发状态机业务冲突（10500002，HTTP 409；B6B-P2-2）。
            addError(operation, "409", "业务状态冲突");
        }
        addError(operation, "401", "未认证或签名无效");
        addError(operation, "403", "无权限或 IP 不在白名单");
        addError(operation, "404", "资源不存在或越权同形返回");
        addError(operation, "429", "限流或配额超限");
        addError(operation, "500", "系统内部错误（不含堆栈/细节）");
    }

    private String tenantScope(String path) {
        if (path.startsWith("/v1/callback/") || path.equals("/v1/helper/ping")) {
            return "PUBLIC";
        }
        if (path.startsWith("/v1/admin/")) {
            return "PLATFORM";
        }
        if (path.startsWith("/v1/partner/")) {
            return "SERVICE_PROVIDER";
        }
        if (path.startsWith("/v1/mch/")) {
            return "MERCHANT";
        }
        if (path.startsWith("/v1/dm/")) {
            return "DIRECT_MERCHANT";
        }
        if (path.startsWith("/v1/auth/") || path.startsWith("/v1/account/")) {
            return "PLATFORM";
        }
        return "MERCHANT";
    }

    private String permissionCode(HandlerMethod handlerMethod) {
        RequirePermission required = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), RequirePermission.class);
        if (required == null) {
            required = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(),
                    RequirePermission.class);
        }
        if (required != null) {
            return required.value();
        }
        String path = handlerMethodPath(handlerMethod);
        if (path.startsWith("/v1/callback/") || path.equals("/v1/helper/ping")) {
            return "PUBLIC";
        }
        // 身份族与开放 API：开放 API 以应用签名认证，不设按钮级权限码（12 §9）。
        return "INTERNAL";
    }

    private String handlerMethodPath(HandlerMethod handlerMethod) {
        org.springframework.web.bind.annotation.RequestMapping mapping =
                AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(),
                        org.springframework.web.bind.annotation.RequestMapping.class);
        if (mapping != null) {
            String[] values = mapping.path().length > 0 ? mapping.path() : mapping.value();
            if (values.length > 0) {
                return values[0];
            }
        }
        return "";
    }

    private String idempotency(String path, String method) {
        if (path.equals("/v1/auth/login") || path.equals("/v1/auth/logout")
                || path.equals("/v1/auth/refresh")) {
            return "SESSION";
        }
        if ("GET".equals(method) || "HEAD".equals(method)) {
            return "NATURAL";
        }
        if (path.equals("/v1/pay/unified") || path.equals("/v1/pay/close")
                || path.equals("/v1/pay/reverse") || path.equals("/v1/refund/apply")) {
            return "REQUIRED";
        }
        if (path.equals("/v1/dm/refunds")) {
            // 直连退款按 outRefundNo 幂等键。
            return "KEY";
        }
        return "NONE";
    }

    private String auditAction(String path, String method) {
        if ("GET".equals(method) || "HEAD".equals(method)) {
            return "READ";
        }
        // B6B-P3-5：按动作语义标注，避免状态变更/审批决定落成 CREATE。
        if (path.endsWith("/channel/status")) {
            return "STATUS";
        }
        if (path.endsWith("/approvals/decide")) {
            return "APPROVE";
        }
        if (path.endsWith("/close")) {
            return "CLOSE";
        }
        if (path.equals("/v1/dm/refunds")) {
            return "REFUND";
        }
        if (path.endsWith("/profile/submit")) {
            return "SUBMIT";
        }
        if (path.contains("approve") || path.contains("/review")) {
            return "APPROVE";
        }
        return "CREATE";
    }

    private void addError(Operation operation, String code, String description) {
        if (!operation.getResponses().containsKey(code)) {
            operation.getResponses().addApiResponse(code,
                    new ApiResponse().description(description));
        }
    }
}
