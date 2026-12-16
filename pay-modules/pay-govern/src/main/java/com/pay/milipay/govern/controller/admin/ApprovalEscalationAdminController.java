package com.pay.milipay.govern.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.service.ApprovalEscalationService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * §15.1（第 3213 行）审批节点超时升级的手动触发入口。
 *
 * <p>定时任务已在 {@code ApprovalEscalationServiceImpl#poll} 里跑；这里提供手动触发，
 * 用于运维补跑与联调验证，避免只能靠等 10 分钟观察结果。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ApprovalEscalationAdminController {

    private final ApprovalEscalationService service;

    public ApprovalEscalationAdminController(ApprovalEscalationService service) {
        this.service = service;
    }

    @PostMapping("/v1/admin/govern/approvals/escalate")
    @RequirePermission(PermissionCodes.GOV_APPROVAL_ESCALATE)
    public Result<ApprovalEscalationService.ScanResult> escalateNow() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return Result.ok(service.scan(java.time.LocalDateTime.now()),
                TraceContext.requestId(), TraceContext.traceId());
    }
}
