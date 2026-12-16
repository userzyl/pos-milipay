package com.pay.milipay.route.controller.admin;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.route.controller.dto.RouteRuleVo;
import com.pay.milipay.route.controller.dto.RouteWeightVo;
import com.pay.milipay.route.controller.dto.DegradeSwitchVo;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.route.service.RouteAdminService;
import com.pay.milipay.contracts.route.RouteApi;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.pay.milipay.route.controller.dto.*;

/** 路由规则/权重/降级管理（平台域）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class RouteAdminController {

    private final RouteAdminService service;
    private final RouteApi routeApi;

    public RouteAdminController(RouteAdminService service, RouteApi routeApi) {
        this.service = service;
        this.routeApi = routeApi;
    }

    @PostMapping("/v1/admin/route/decide")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_DECISION_READ)
    public Result<RouteApi.RouteDecision> decide(@RequestBody RouteApi.RouteCommand command) {
        requirePlatform();
        return Result.ok(routeApi.decide(command), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/route/rules")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_RULE_READ)
    public Result<List<RouteRuleVo>> rules() {
        requirePlatform();
        return Result.ok(RouteRuleVo.ofList(service.rules()), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/route/rules/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_RULE_DETAIL)
    public Result<RouteRuleVo> rule(@RequestParam("rule_no") String ruleNo) {
        requirePlatform();
        return Result.ok(RouteRuleVo.of(service.rule(ruleNo)), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/route/rules/options")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_RULE_OPTIONS)
    public Result<List<RuleOption>> ruleOptions() {
        requirePlatform();
        return Result.ok(service.ruleOptions().stream()
                        .map(r -> new RuleOption(r.ruleNo(), r.ruleName(), r.status(), r.version())).toList(),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/rules/status")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_RULE_STATUS)
    public Result<RouteRuleVo> ruleStatus(@RequestBody RuleStatusRequest request) {
        requirePlatform();
        if (request == null || request.ruleNo() == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(RouteRuleVo.of(service.changeStatus(request.ruleNo(), request.status())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/rule")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_RULE_WRITE)
    public Result<Void> saveRule(@RequestBody RouteRuleRequest rule) {
        requirePlatform();
        service.saveRule(rule.toCommand());
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/route/weights")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_WEIGHT_READ)
    public Result<List<RouteWeightVo>> weights() {
        requirePlatform();
        return Result.ok(RouteWeightVo.ofList(service.weights()), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/weight")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_WEIGHT_WRITE)
    public Result<Void> saveWeight(@RequestBody RouteWeightRequest weight) {
        requirePlatform();
        service.saveWeight(weight.toCommand());
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/route/degrades")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_DEGRADE_READ)
    public Result<List<DegradeSwitchVo>> degrades() {
        requirePlatform();
        return Result.ok(DegradeSwitchVo.ofList(service.degrades()), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/degrade")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_DEGRADE_WRITE)
    public Result<Void> degrade(@RequestBody RouteDegradeRequest degrade) {
        requirePlatform();
        service.triggerDegrade(degrade.toCommand());
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/route/recover")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.ROUTE_RECOVER_WRITE)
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
