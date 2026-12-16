package com.pay.milipay.channel.controller.admin;

import com.pay.milipay.channel.service.SourceReadinessService;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 号源就绪自检端点（M01 / 裁决 19）：列出"缺权重/成本/凭证/能力位"的 EFFECTIVE 号源。
 * 只读，平台侧可见。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class SourceReadinessAdminController {

    private final SourceReadinessService service;

    public SourceReadinessAdminController(SourceReadinessService service) {
        this.service = service;
    }

    @GetMapping("/v1/admin/source/readiness")
    @RequirePermission(PermissionCodes.CHANNEL_SOURCE_READINESS)
    public Result<List<SourceReadinessService.ReadinessIssue>> readiness() {
        requirePlatform();
        return Result.ok(service.check(), TraceContext.requestId(), TraceContext.traceId());
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }
}
