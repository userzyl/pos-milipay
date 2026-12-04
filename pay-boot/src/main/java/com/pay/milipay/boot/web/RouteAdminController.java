package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.route.entity.DegradeSwitchPO;
import com.pay.milipay.route.entity.RouteRulePO;
import com.pay.milipay.route.entity.RouteWeightPO;
import com.pay.milipay.route.service.RouteAdminService;
import com.pay.milipay.contracts.route.RouteApi;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 路由规则/权重/降级管理（平台域）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class RouteAdminController {

    public record RecoverRequest(Long id, String reason) {
    }

    private final RouteAdminService service;
    private final RouteApi routeApi;

    public RouteAdminController(RouteAdminService service, RouteApi routeApi) {
        this.service = service;
        this.routeApi = routeApi;
    }

    @PostMapping("/v1/admin/route/decide")
    public Result<RouteApi.RouteDecision> decide(@RequestBody RouteApi.RouteCommand command) {
        requirePlatform();
        return Result.ok(routeApi.decide(command), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/route/rules")
    public Result<List<RouteRulePO>> rules() {
        requirePlatform();
        return Result.ok(service.rules(), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/rule")
    public Result<Void> saveRule(@RequestBody RouteRulePO rule) {
        requirePlatform();
        service.saveRule(rule);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/route/weights")
    public Result<List<RouteWeightPO>> weights() {
        requirePlatform();
        return Result.ok(service.weights(), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/weight")
    public Result<Void> saveWeight(@RequestBody RouteWeightPO weight) {
        requirePlatform();
        service.saveWeight(weight);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/route/degrades")
    public Result<List<DegradeSwitchPO>> degrades() {
        requirePlatform();
        return Result.ok(service.degrades(), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/degrade")
    public Result<Void> degrade(@RequestBody DegradeSwitchPO degrade) {
        requirePlatform();
        service.triggerDegrade(degrade);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/recover")
    public Result<Void> recover(@RequestBody RecoverRequest request) {
        requirePlatform();
        if (request == null || request.id() == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        service.recover(request.id(), request.reason());
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }
}
