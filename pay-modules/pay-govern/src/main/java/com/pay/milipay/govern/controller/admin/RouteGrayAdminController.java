package com.pay.milipay.govern.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.controller.dto.GrayPromoteRequest;
import com.pay.milipay.govern.controller.dto.GrayRollbackRequest;
import com.pay.milipay.govern.controller.dto.GrayStartRequest;
import com.pay.milipay.govern.controller.dto.RouteGrayVo;
import com.pay.milipay.govern.service.RouteGrayService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * §8.4（第 2344 行）路由灰度放量与一键回退入口。
 *
 * <p>"只有灰度没有回退，等于只减速不刹车"——回退是本控制器的核心能力，
 * 不设"必须处于某档才能退"的限制。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class RouteGrayAdminController {

    private final RouteGrayService service;

    public RouteGrayAdminController(RouteGrayService service) {
        this.service = service;
    }

    @GetMapping("/v1/admin/route/gray/list")
    @RequirePermission(PermissionCodes.ROUTE_GRAY_LIST)
    public Result<List<RouteGrayVo>> list(@RequestParam(value = "rule_code", required = false)
                                          String ruleCode,
                                          @RequestParam(value = "status", required = false)
                                          String status) {
        requirePlatform();
        return Result.ok(service.list(ruleCode, status).stream().map(RouteGrayVo::of).toList(),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/route/gray/detail")
    @RequirePermission(PermissionCodes.ROUTE_GRAY_READ)
    public Result<RouteGrayVo> detail(@RequestParam("release_no") String releaseNo) {
        requirePlatform();
        return Result.ok(RouteGrayVo.of(service.detail(releaseNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/gray/start")
    @RequirePermission(PermissionCodes.ROUTE_GRAY_START)
    public Result<RouteGrayVo> start(@RequestBody GrayStartRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.ruleCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(RouteGrayVo.of(service.start(request.ruleCode(), request.spNo(),
                        request.previousReleaseNo(), claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/gray/promote")
    @RequirePermission(PermissionCodes.ROUTE_GRAY_PROMOTE)
    public Result<RouteGrayVo> promote(@RequestBody GrayPromoteRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.releaseNo() == null || request.stageBp() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(RouteGrayVo.of(service.promote(request.releaseNo(), request.stageBp(),
                        claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/gray/rollback")
    @RequirePermission(PermissionCodes.ROUTE_GRAY_ROLLBACK)
    public Result<RouteGrayVo> rollback(@RequestBody GrayRollbackRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.releaseNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(RouteGrayVo.of(service.rollback(request.releaseNo(), request.reason(),
                        claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
