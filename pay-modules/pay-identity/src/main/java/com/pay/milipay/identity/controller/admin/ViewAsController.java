package com.pay.milipay.identity.controller.admin;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.identity.service.ViewAsState;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.isolation.context.DataScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import com.pay.milipay.identity.controller.dto.*;

/**
 * 只看模式进入/退出。进入与退出都必须二次验证（当前密码），并各写一条审计；
 * 进入后所有写操作由入口过滤器拒绝（403），不允许“先写后提示”。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class ViewAsController {

    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");

    private final IdentityApi identityApi;
    private final ViewAsState state;

    /** §15.2：代操作审批链（pay-govern 提供）；未装配时退化为旧只看模式。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.ActAsApi> actAsApiProvider;

    /** S09：安全事件日志契约（LogWriteApi 基础批）；未装配（单测）时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public ViewAsController(IdentityApi identityApi, ViewAsState state) {
        this.identityApi = identityApi;
        this.state = state;
    }

    /** S09 / §15.6：越权拒绝写安全事件（PERMISSION_DENIED）；未装配跳过、失败由实现方降级。 */
    private void auditDenied(TokenClaims claims) {
        com.pay.milipay.contracts.govern.LogWriteApi writer =
                logWriteApiProvider == null ? null : logWriteApiProvider.getIfAvailable();
        if (writer == null) {
            return;
        }
        writer.appendSecurityEventLog(
                new com.pay.milipay.contracts.govern.LogWriteApi.SecurityEventLogEntry(
                        "PERMISSION_DENIED", "P1",
                        claims == null ? null : claims.accountId(),
                        claims == null ? null : claims.tenantId(),
                        "代操作（view-as）入口越权拒绝",
                        com.pay.milipay.common.trace.TraceContext.traceId()));
    }

    @PostMapping("/v1/admin/view-as")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.GOV_ACTAS_APPLY)
    public Result<Void> viewAs(@RequestBody ViewAsRequest request) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            auditDenied(claims);
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        if (request == null || request.action() == null || request.password() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (!identityApi.verifyPassword(claims.accountId(), request.password())) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        if ("ENTER".equalsIgnoreCase(request.action())) {
            if (request.targetTenantId() == null || request.targetTenantId().isBlank()) {
                throw new BizException(CommonErrorCode.PARAM_MISSING);
            }
            com.pay.milipay.contracts.govern.ActAsApi actAs =
                    actAsApiProvider == null ? null : actAsApiProvider.getIfAvailable();
            if (actAs != null) {
                // §15.2：代操作须双人复核 + 原因必填 + 审批单号；未通过不得进入
                if (request.approvalNo() == null || request.approvalNo().isBlank()
                        || request.reason() == null || request.reason().isBlank()) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "代操作需审批单号与原因（§15.2）");
                }
                String actor = String.valueOf(claims.accountId());
                if (!actAs.canEnter(request.approvalNo(), actor, request.targetTenantId())) {
                    throw new BizException(CommonErrorCode.NO_PERMISSION,
                            "代操作审批未通过或已过期（单次最长 24 小时，§15.2）");
                }
                actAs.recordEnter(new com.pay.milipay.contracts.govern.ActAsApi.Entry(
                        actor, claims.tenantId(), request.targetTenantId(),
                        request.scopeJson(), request.approvalNo(), java.time.LocalDateTime.now(),
                        java.time.LocalDateTime.now().plusHours(24), request.reason(),
                        com.pay.milipay.common.trace.TraceContext.traceId()));
            }
            state.enter(claims.sessionId(), request.targetTenantId());
            AUDIT.info("action=VIEW_AS_ENTER actor={} target={} approval={}", claims.accountId(),
                    request.targetTenantId(), request.approvalNo());
        } else if ("EXIT".equalsIgnoreCase(request.action())) {
            String target = request.targetTenantId() == null
                    ? state.target(claims.sessionId()) : request.targetTenantId();
            com.pay.milipay.contracts.govern.ActAsApi actAs =
                    actAsApiProvider == null ? null : actAsApiProvider.getIfAvailable();
            if (actAs != null && request.approvalNo() != null && !request.approvalNo().isBlank()) {
                actAs.recordExit(new com.pay.milipay.contracts.govern.ActAsApi.Entry(
                        String.valueOf(claims.accountId()), claims.tenantId(), target,
                        request.scopeJson(), request.approvalNo(), java.time.LocalDateTime.now(),
                        java.time.LocalDateTime.now(), "退出代操作", 
                        com.pay.milipay.common.trace.TraceContext.traceId()));
            }
            state.exit(claims.sessionId());
            AUDIT.info("action=VIEW_AS_EXIT actor={} target={}", claims.accountId(), target);
        } else {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }
}
