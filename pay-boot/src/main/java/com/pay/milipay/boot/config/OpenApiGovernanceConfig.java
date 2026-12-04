package com.pay.milipay.boot.config;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 治理标注（P2-14）：按真实路由语义补齐字段门禁所需扩展与统一错误响应。
 *
 * <p>不逐接口写假权限码：后台族统一标 INTERNAL，公开族标 PUBLIC；
 * 租户域按路径族映射；幂等按已实现语义（下单/退款/关单/分账 REQUIRED，查询 NATURAL，登录 SESSION）。
 * 错误响应为统一信封可能返回的 400/401/403/404/429/500。</p>
 */
@Configuration
public class OpenApiGovernanceConfig {

    @Bean
    public OpenApiCustomizer governanceCustomizer() {
        return openApi -> openApi.getPaths().forEach((path, item) ->
                item.readOperationsMap().forEach((method, operation) -> decorate(path, method.name(), operation)));
    }

    private void decorate(String path, String method, Operation operation) {
        operation.addExtension("x-tenant-scope", tenantScope(path));
        operation.addExtension("x-permission-code", permissionCode(path));
        operation.addExtension("x-idempotency", idempotency(path, method));
        operation.addExtension("x-audit-action", auditAction(path, method));

        addError(operation, "400", "参数或业务校验失败");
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
        if (path.startsWith("/v1/auth/") || path.startsWith("/v1/account/")) {
            return "PLATFORM";
        }
        return "MERCHANT";
    }

    private String permissionCode(String path) {
        if (path.startsWith("/v1/callback/") || path.equals("/v1/helper/ping")) {
            return "PUBLIC";
        }
        // 开放 API 以应用签名认证；后台/身份族为内部会话接口
        return path.startsWith("/v1/admin/") || path.startsWith("/v1/account/")
                || path.startsWith("/v1/auth/") ? "INTERNAL" : "INTERNAL";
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
        return "NONE";
    }

    private String auditAction(String path, String method) {
        if ("GET".equals(method) || "HEAD".equals(method)) {
            return "READ";
        }
        if (path.endsWith("/close")) {
            return "CLOSE";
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
