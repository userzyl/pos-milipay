package com.pay.milipay.boot.workbench;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 运营端工作台聚合接口（P-OP 工作台，前端 `/v1/admin/workbench`）。
 *
 * <p>与 fixtures 快照同构：kpi / chain / todos / exceptions / channel_split / trend / success。
 * 仅平台数据域可访问；权限码 `admin.workbench.read`（平台管理员默认授予）。</p>
 */
@RestController
public class AdminWorkbenchController {

    private final AdminWorkbenchService service;

    public AdminWorkbenchController(AdminWorkbenchService service) {
        this.service = service;
    }

    @GetMapping("/v1/admin/workbench")
    @RequirePermission(PermissionCodes.ADMIN_WORKBENCH_READ)
    public Result<Map<String, Object>> workbench() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return Result.ok(service.snapshot(), TraceContext.requestId(), TraceContext.traceId());
    }
}
