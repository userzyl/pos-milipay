package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.channel.entity.ChannelCapabilityPO;
import com.pay.milipay.channel.entity.ChannelMaintainWindowPO;
import com.pay.milipay.channel.entity.ChannelStatusMapPO;
import com.pay.milipay.channel.entity.CategoryPO;
import com.pay.milipay.channel.entity.CostVersionPO;
import com.pay.milipay.channel.entity.SourceAppidPO;
import com.pay.milipay.channel.entity.SourceCapacityPO;
import com.pay.milipay.channel.entity.SourceHealthPO;
import com.pay.milipay.channel.entity.SourceScenePO;
import com.pay.milipay.channel.service.CapacityReservationService;
import com.pay.milipay.channel.service.ChannelAdminService;
import com.pay.milipay.channel.service.ChannelAdminService.ChannelView;
import com.pay.milipay.channel.service.ChannelAdminService.SourceView;
import com.pay.milipay.channel.service.ChannelConfigService;
import com.pay.milipay.channel.service.SourceTabService;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 渠道/号源管理端接口（P2-02 核心切片）。只允许平台域访问；
 * 号源状态写操作由 ChannelAdminService 做状态机与四要素校验。
 */
@RestController
@Tag(name = "渠道管理", description = "渠道、号源五页签、容量与状态管理")
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelAdminController {

    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");

    public record SourceStatusRequest(String sourceNo, String status) {
    }

    public record ReserveRequest(String sourceNo, Long limitFen, Long amountFen, Long ttlSeconds) {
    }

    private final ChannelAdminService service;
    private final ChannelConfigService configService;
    private final SourceTabService sourceTabService;
    private final CapacityReservationService capacityService;

    public ChannelAdminController(ChannelAdminService service, ChannelConfigService configService,
                                  SourceTabService sourceTabService,
                                  CapacityReservationService capacityService) {
        this.service = service;
        this.configService = configService;
        this.sourceTabService = sourceTabService;
        this.capacityService = capacityService;
    }

    @Operation(summary = "渠道列表")
    @GetMapping("/v1/admin/channel/list")
    public Result<List<ChannelView>> channels() {
        requirePlatform();
        return Result.ok(service.channels(), TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(summary = "号源列表")
    @GetMapping("/v1/admin/source/list")
    public Result<List<SourceView>> sources(@RequestParam(name = "channel_code", required = false) String channelCode) {
        requirePlatform();
        return Result.ok(service.sources(channelCode), TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(summary = "号源状态变更")
    @PostMapping("/v1/admin/source/status")
    public Result<SourceView> changeStatus(@RequestBody SourceStatusRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.sourceNo() == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SourceView view = service.changeStatus(request.sourceNo(), request.status());
        AUDIT.info("action=SOURCE_STATUS_CHANGE actor={} source={} status={}",
                claims.accountId(), request.sourceNo(), request.status());
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    // ---- 渠道配置：能力/状态码/类目/维护窗口 ----

    @GetMapping("/v1/admin/channel/capabilities")
    public Result<List<ChannelCapabilityPO>> capabilities(@RequestParam("channel_code") String channelCode) {
        requirePlatform();
        return Result.ok(configService.capabilities(channelCode), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel/capability")
    public Result<Void> saveCapability(@RequestBody ChannelConfigService.CapabilityCommand command) {
        requirePlatform();
        configService.saveCapability(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/channel/status-map")
    public Result<List<ChannelStatusMapPO>> statusMap(@RequestParam("channel_code") String channelCode) {
        requirePlatform();
        return Result.ok(configService.statusMap(channelCode), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel/status-map")
    public Result<Void> saveStatusMap(@RequestBody ChannelConfigService.StatusMapCommand command) {
        requirePlatform();
        configService.saveStatusMap(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/channel/categories")
    public Result<List<CategoryPO>> categories() {
        requirePlatform();
        return Result.ok(configService.categories(), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel/category")
    public Result<Void> saveCategory(@RequestBody ChannelConfigService.CategoryCommand command) {
        requirePlatform();
        configService.saveCategory(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/channel/maintain-window")
    public Result<List<ChannelMaintainWindowPO>> windows(@RequestParam("channel_code") String channelCode) {
        requirePlatform();
        return Result.ok(configService.windows(channelCode), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel/maintain-window")
    public Result<Void> saveWindow(@RequestBody ChannelConfigService.WindowCommand command) {
        requirePlatform();
        configService.saveWindow(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    // ---- 号源五页签 + 成本版本 ----

    @GetMapping("/v1/admin/source/capacity")
    public Result<SourceCapacityPO> capacity(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(sourceTabService.capacity(sourceNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/capacity")
    public Result<Void> saveCapacity(@RequestBody SourceTabService.CapacityCommand command) {
        requirePlatform();
        sourceTabService.saveCapacity(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/scenes")
    public Result<List<SourceScenePO>> scenes(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(sourceTabService.scenes(sourceNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/scene")
    public Result<Void> saveScene(@RequestBody SourceTabService.SceneCommand command) {
        requirePlatform();
        sourceTabService.saveScene(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/appids")
    public Result<List<SourceAppidPO>> appids(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(sourceTabService.appids(sourceNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/appid")
    public Result<Void> saveAppid(@RequestBody SourceTabService.AppidCommand command) {
        requirePlatform();
        sourceTabService.saveAppid(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/param")
    public Result<SourceTabService.ParamView> param(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(sourceTabService.param(sourceNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/param")
    public Result<Void> saveParam(@RequestBody SourceTabService.ParamCommand command) {
        requirePlatform();
        sourceTabService.saveParam(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/health")
    public Result<List<SourceHealthPO>> health(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(sourceTabService.health(sourceNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/cost-versions")
    public Result<List<CostVersionPO>> costVersions(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(sourceTabService.costVersions(sourceNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/cost-version")
    public Result<Void> saveCost(@RequestBody SourceTabService.CostCommand command) {
        requirePlatform();
        sourceTabService.saveCost(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    /** 容量预占验证入口（平台运维/压测用），实际下单在 trade 内调用服务方法。 */
    @Operation(summary = "容量预占验证")
    @PostMapping("/v1/admin/source/reserve")
    public Result<Boolean> reserve(@RequestBody ReserveRequest request) {
        requirePlatform();
        if (request == null || request.sourceNo() == null || request.limitFen() == null
                || request.amountFen() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        long ttl = request.ttlSeconds() == null ? 90_000L : request.ttlSeconds();
        return Result.ok(capacityService.reserve(request.sourceNo(), request.limitFen(),
                request.amountFen(), ttl), TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
