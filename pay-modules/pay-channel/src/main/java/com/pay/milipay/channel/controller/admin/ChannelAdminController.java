package com.pay.milipay.channel.controller.admin;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.channel.controller.dto.ChannelCapabilityVo;
import com.pay.milipay.channel.controller.dto.ChannelStatusMapVo;
import com.pay.milipay.channel.controller.dto.CategoryVo;
import com.pay.milipay.channel.controller.dto.ChannelMaintainWindowVo;
import com.pay.milipay.channel.controller.dto.SourceCapacityVo;
import com.pay.milipay.channel.controller.dto.SourceSceneVo;
import com.pay.milipay.channel.controller.dto.SourceAppidVo;
import com.pay.milipay.channel.controller.dto.SourceHealthVo;
import com.pay.milipay.channel.controller.dto.CostVersionVo;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.channel.service.CapacityReservationService;
import com.pay.milipay.channel.service.ChannelAdminService;
import com.pay.milipay.channel.service.ChannelAdminService.ChannelView;
import com.pay.milipay.channel.service.ChannelAdminService.SourceView;
import com.pay.milipay.channel.service.ChannelConfigService;
import com.pay.milipay.channel.service.SourceTabService;
import com.pay.milipay.channel.service.SourceCredentialService;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.fasterxml.jackson.annotation.JsonProperty;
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
import com.pay.milipay.channel.controller.dto.*;

/**
 * 渠道/号源管理端接口（P2-02 核心切片）。只允许平台域访问；
 * 号源状态写操作由 ChannelAdminService 做状态机与四要素校验。
 */
@RestController
@Tag(name = "渠道管理", description = "渠道、号源五页签、容量与状态管理")
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelAdminController {

    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");

    public record ChannelStatusRequest(@JsonProperty("channel_code") String channelCode,
                                       @JsonProperty("status") String status) {
    }

    public record CreateChannelRequest(@JsonProperty("channel_code") String channelCode,
                                       @JsonProperty("channel_name") String channelName,
                                       @JsonProperty("channel_type") String channelType,
                                       @JsonProperty("coop_level") String coopLevel,
                                       @JsonProperty("sort_no") Integer sortNo,
                                       @JsonProperty("remark") String remark,
                                       @JsonProperty("access_mode") String accessMode,
                                       @JsonProperty("merchant_no") String merchantNo,
                                       @JsonProperty("adapter_impl") String adapterImpl,
                                       @JsonProperty("cost_version") String costVersion,
                                       @JsonProperty("maintain_window") String maintainWindow,
                                       @JsonProperty("settle_mode") String settleMode) {
    }

    /** §4.10.1 编辑渠道：只允许名称/备注/维护窗口/默认成本版本。 */
    public record UpdateChannelRequest(@JsonProperty("channel_code") String channelCode,
                                       @JsonProperty("channel_name") String channelName,
                                       @JsonProperty("remark") String remark,
                                       @JsonProperty("maintain_window") String maintainWindow,
                                       @JsonProperty("default_cost_version") String defaultCostVersion,
                                       // 以下三项若传入且与现值不同，服务端明确拒绝
                                       @JsonProperty("cost_version") String costVersion,
                                       @JsonProperty("channel_type") String channelType,
                                       @JsonProperty("adapter_impl") String adapterImpl,
                                       @JsonProperty("access_mode") String accessMode) {
    }

    public record CreateSourceRequest(@JsonProperty("source_no") String sourceNo,
                                      @JsonProperty("channel_code") String channelCode,
                                      @JsonProperty("source_name") String sourceName,
                                      @JsonProperty("owner_tenant_id") String ownerTenantId,
                                      @JsonProperty("upstream_type") String upstreamType,
                                      @JsonProperty("scenes") List<String> scenes,
                                      @JsonProperty("cost_version_ref") String costVersionRef,
                                      @JsonProperty("credential_ref") String credentialRef,
                                      // §4.10.2 前端字段
                                      @JsonProperty("sp_no") String spNo,
                                      @JsonProperty("region_tag") String regionTag,
                                      @JsonProperty("access_mode") String accessMode,
                                      @JsonProperty("cost_version") String costVersion) {
    }

    /** §4.10.2 编辑号源：归属/渠道/通道商模式传入不同值会被拒绝。 */
    public record UpdateSourceRequest(@JsonProperty("source_no") String sourceNo,
                                      @JsonProperty("source_name") String sourceName,
                                      @JsonProperty("remark") String remark,
                                      @JsonProperty("cost_version_ref") String costVersionRef,
                                      @JsonProperty("credential_ref") String credentialRef,
                                      @JsonProperty("timeout_ms") Integer timeoutMs,
                                      @JsonProperty("retry_times") Integer retryTimes,
                                      @JsonProperty("close_seconds") Integer closeSeconds,
                                      @JsonProperty("owner_tenant_id") String ownerTenantId,
                                      @JsonProperty("channel_code") String channelCode,
                                      @JsonProperty("upstream_type") String upstreamType) {
    }

    /** §4.8 迁移发起。 */
    public record MigrateSourceRequest(@JsonProperty("source_no") String sourceNo,
                                       @JsonProperty("target_sp_no") String targetSpNo,
                                       @JsonProperty("reason") String reason) {
    }

    /** §4.8 迁移审批。 */
    public record ApproveMigrationRequest(@JsonProperty("migration_no") String migrationNo,
                                          @JsonProperty("remark") String remark) {
    }

    /** §4.10.3 批量动作。 */
    public record SourceBatchRequest(@JsonProperty("source_nos") List<String> sourceNos,
                                     @JsonProperty("reason") String reason,
                                     @JsonProperty("message") String message) {
    }

    private final ChannelAdminService service;
    private final ChannelConfigService configService;
    private final SourceTabService sourceTabService;
    private final CapacityReservationService capacityService;
    private final SourceCredentialService credentialService;

    public ChannelAdminController(ChannelAdminService service, ChannelConfigService configService,
                                  SourceTabService sourceTabService,
                                  CapacityReservationService capacityService,
                                  SourceCredentialService credentialService) {
        this.service = service;
        this.configService = configService;
        this.sourceTabService = sourceTabService;
        this.capacityService = capacityService;
        this.credentialService = credentialService;
    }

    @Operation(summary = "渠道列表")
    @GetMapping("/v1/admin/channel/list")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CHANNEL_READ)
    public Result<List<ChannelView>> channels(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "access_mode", required = false) String accessMode,
            @RequestParam(name = "keyword", required = false) String keyword) {
        requirePlatform();
        return Result.ok(service.channels(status, accessMode, keyword),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(summary = "渠道详情")
    @GetMapping("/v1/admin/channel/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CHANNEL_DETAIL)
    public Result<ChannelView> channel(@RequestParam("channel_code") String channelCode) {
        requirePlatform();
        return Result.ok(service.channel(channelCode), TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(summary = "渠道下拉选项")
    @PostMapping("/v1/admin/channel/status")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CHANNEL_STATUS)
    public Result<ChannelView> channelStatus(@RequestBody ChannelStatusRequest request) {
        requirePlatform();
        if (request == null || request.channelCode() == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.changeChannelStatus(request.channelCode(), request.status()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** M-04：渠道创建（新建默认 OFFLINE）。 */
    @PostMapping("/v1/admin/channel/create")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CHANNEL_CREATE)
    public Result<ChannelView> createChannel(@RequestBody CreateChannelRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.createChannel(new ChannelAdminService.CreateChannelCommand(
                        request.channelCode(), request.channelName(), request.channelType(),
                        request.coopLevel(), request.sortNo(), request.remark(),
                        request.accessMode(), request.merchantNo(), request.adapterImpl(),
                        request.costVersion(), request.maintainWindow(), request.settleMode())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** §4.10.1：编辑渠道（仅名称/备注/维护窗口/默认成本版本；不可改项明确拒绝）。 */
    @PostMapping("/v1/admin/channel/update")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CHANNEL_CREATE)
    public Result<ChannelView> updateChannel(@RequestBody UpdateChannelRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String defaultCostVersion = request.defaultCostVersion() == null
                ? request.costVersion() : request.defaultCostVersion();
        return Result.ok(service.updateChannel(new ChannelAdminService.UpdateChannelCommand(
                        request.channelCode(), request.channelName(), request.remark(),
                        request.maintainWindow(), defaultCostVersion, request.channelType(),
                        request.adapterImpl(), request.accessMode(), claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** S01：号源创建（source_no 可空由系统生成；返回号源视图 + 就绪自检缺项清单）。 */
    @PostMapping("/v1/admin/source/create")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SOURCE_CREATE)
    public Result<ChannelAdminService.SourceCreateResult> createSource(@RequestBody CreateSourceRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // §4.10.2：前端只传 sp_no；owner_tenant_id 缺省时按 sp_no 兜底（项目口径 tenant_id = 主体号）。
        String ownerTenantId = request.ownerTenantId() == null || request.ownerTenantId().isBlank()
                ? request.spNo() : request.ownerTenantId();
        return Result.ok(service.createSource(new ChannelAdminService.CreateSourceCommand(
                        request.sourceNo(), request.channelCode(), request.sourceName(),
                        ownerTenantId, request.upstreamType(), request.scenes(),
                        request.costVersionRef() == null ? request.costVersion() : request.costVersionRef(),
                        request.credentialRef(), request.spNo(), request.regionTag(),
                        request.accessMode())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** §4.10.2：编辑号源（归属/渠道/通道商模式不可改）。 */
    @PostMapping("/v1/admin/source/update")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SOURCE_CREATE)
    public Result<SourceView> updateSource(@RequestBody UpdateSourceRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.updateSource(new ChannelAdminService.UpdateSourceCommand(
                        request.sourceNo(), request.sourceName(), request.remark(),
                        request.costVersionRef(), request.credentialRef(), request.timeoutMs(),
                        request.retryTimes(), request.closeSeconds(), request.ownerTenantId(),
                        request.channelCode(), request.upstreamType(), claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** §4.8：发起迁移（写迁移单，待审批；不改归属）。 */
    @PostMapping("/v1/admin/source/migrate")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SOURCE_CREATE)
    public Result<ChannelAdminService.SourceMigrationView> migrateSource(
            @RequestBody MigrateSourceRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.sourceNo() == null || request.targetSpNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.migrateSource(new ChannelAdminService.MigrateSourceCommand(
                        request.sourceNo(), request.targetSpNo(), request.reason(),
                        claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** §4.8：审批通过后执行归属变更并写审计。 */
    @PostMapping("/v1/admin/source/migrate/approve")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SOURCE_CREATE)
    public Result<ChannelAdminService.SourceMigrationView> approveMigration(
            @RequestBody ApproveMigrationRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.migrationNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.approveMigration(request.migrationNo(), claims.accountId(),
                        request.remark()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/channel/options")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CHANNEL_OPTIONS)
    public Result<List<OptionView>> channelOptions() {
        requirePlatform();
        return Result.ok(service.channels().stream()
                .map(c -> new OptionView(c.channelCode(), c.channelName())).toList(),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(summary = "号源详情")
    @GetMapping("/v1/admin/source/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SOURCE_DETAIL)
    public Result<SourceView> source(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(service.source(sourceNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(summary = "号源下拉选项")
    @GetMapping("/v1/admin/source/options")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SOURCE_OPTIONS)
    public Result<List<OptionView>> sourceOptions(
            @RequestParam(name = "channel_code", required = false) String channelCode) {
        requirePlatform();
        return Result.ok(service.sources(channelCode).stream()
                .map(s -> new OptionView(s.sourceNo(), s.sourceName())).toList(),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(summary = "号源列表")
    @GetMapping("/v1/admin/source/list")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SOURCE_READ)
    public Result<List<SourceView>> sources(
            @RequestParam(name = "channel_code", required = false) String channelCode,
            @RequestParam(name = "source_no", required = false) String sourceNo,
            @RequestParam(name = "source_name", required = false) String sourceName,
            @RequestParam(name = "sp_no", required = false) String spNo,
            @RequestParam(name = "owner_tenant_id", required = false) String ownerTenantId,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "scene", required = false) String scene,
            @RequestParam(name = "quota_warning", required = false) Boolean quotaWarning) {
        requirePlatform();
        boolean legacy = sourceNo == null && sourceName == null && spNo == null
                && ownerTenantId == null && status == null && scene == null && quotaWarning == null;
        if (legacy) {
            return Result.ok(service.sources(channelCode), TraceContext.requestId(),
                    TraceContext.traceId());
        }
        return Result.ok(service.sources(new ChannelAdminService.SourceQuery(sourceNo, sourceName,
                        spNo, ownerTenantId, channelCode, status, scene, quotaWarning)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(summary = "号源状态变更")
    @PostMapping("/v1/admin/source/status")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_ACCOUNT_ONLINE)
    public Result<SourceView> changeStatus(@RequestBody SourceStatusRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.sourceNo() == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SourceView view = service.changeStatus(request.sourceNo(), request.status(),
                request.reason(), claims.accountId());
        AUDIT.info("action=SOURCE_STATUS_CHANGE actor={} source={} status={} reason={}",
                claims.accountId(), request.sourceNo(), request.status(), request.reason());
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    /** §4.10.3：批量摘路由（写 route_disabled=1），逐条返回真实结果。 */
    @PostMapping("/v1/admin/source/route-remove/batch")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SOURCE_CREATE)
    public Result<List<ChannelAdminService.BatchResult>> routeRemoveBatch(
            @RequestBody SourceBatchRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.sourceNos() == null || request.sourceNos().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.routeRemoveBatch(request.sourceNos(), request.reason(),
                        claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** §4.10.3：批量通知负责人；通知服务不可用时逐条如实失败。 */
    @PostMapping("/v1/admin/source/notify/batch")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SOURCE_CREATE)
    public Result<List<ChannelAdminService.BatchResult>> notifyBatch(
            @RequestBody SourceBatchRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.sourceNos() == null || request.sourceNos().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.notifyOwnersBatch(request.sourceNos(), request.message(),
                        claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    // ---- 渠道配置：能力/状态码/类目/维护窗口 ----

    @GetMapping("/v1/admin/channel/capabilities")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CAPABILITY_READ)
    public Result<List<ChannelCapabilityVo>> capabilities(@RequestParam("channel_code") String channelCode) {
        requirePlatform();
        return Result.ok(ChannelCapabilityVo.ofList(configService.capabilities(channelCode)), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel/capability")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CAPABILITY_WRITE)
    public Result<Void> saveCapability(@RequestBody ChannelConfigService.CapabilityCommand command) {
        requirePlatform();
        configService.saveCapability(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/channel/status-map")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_STATUSMAP_READ)
    public Result<List<ChannelStatusMapVo>> statusMap(@RequestParam("channel_code") String channelCode) {
        requirePlatform();
        return Result.ok(ChannelStatusMapVo.ofList(configService.statusMap(channelCode)), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel/status-map")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CONFIG_WRITE)
    public Result<Void> saveStatusMap(@RequestBody ChannelConfigService.StatusMapCommand command) {
        requirePlatform();
        configService.saveStatusMap(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/channel/categories")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CATEGORY_READ)
    public Result<List<CategoryVo>> categories() {
        requirePlatform();
        return Result.ok(CategoryVo.ofList(configService.categories()), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel/category")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CATEGORY_WRITE)
    public Result<Void> saveCategory(@RequestBody ChannelConfigService.CategoryCommand command) {
        requirePlatform();
        configService.saveCategory(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/channel/maintain-window")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_MAINTENANCE_READ)
    public Result<List<ChannelMaintainWindowVo>> windows(@RequestParam("channel_code") String channelCode) {
        requirePlatform();
        return Result.ok(ChannelMaintainWindowVo.ofList(configService.windows(channelCode)), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel/maintain-window")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_MAINTENANCE_WRITE)
    public Result<Void> saveWindow(@RequestBody ChannelConfigService.WindowCommand command) {
        requirePlatform();
        configService.saveWindow(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    // ---- 号源五页签 + 成本版本 ----

    @GetMapping("/v1/admin/source/capacity")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CAPACITY_READ)
    public Result<SourceCapacityVo> capacity(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(SourceCapacityVo.of(sourceTabService.capacity(sourceNo)), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/capacity")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CAPACITY_WRITE)
    public Result<Void> saveCapacity(@RequestBody SourceTabService.CapacityCommand command) {
        requirePlatform();
        sourceTabService.saveCapacity(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/scenes")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SCENE_READ)
    public Result<List<SourceSceneVo>> scenes(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(SourceSceneVo.ofList(sourceTabService.scenes(sourceNo)), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/scene")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_SCENE_WRITE)
    public Result<Void> saveScene(@RequestBody SourceTabService.SceneCommand command) {
        requirePlatform();
        sourceTabService.saveScene(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/appids")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_APPID_READ)
    public Result<List<SourceAppidVo>> appids(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(SourceAppidVo.ofList(sourceTabService.appids(sourceNo)), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/appid")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_APPID_WRITE)
    public Result<Void> saveAppid(@RequestBody SourceTabService.AppidCommand command) {
        requirePlatform();
        sourceTabService.saveAppid(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/param")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_PARAM_READ)
    public Result<SourceTabService.ParamView> param(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(sourceTabService.param(sourceNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/param")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_PARAM_WRITE)
    public Result<Void> saveParam(@RequestBody SourceTabService.ParamCommand command) {
        requirePlatform();
        sourceTabService.saveParam(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/health")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_HEALTH_READ)
    public Result<List<SourceHealthVo>> health(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(SourceHealthVo.ofList(sourceTabService.health(sourceNo)), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/cost-versions")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_COST_READ)
    public Result<List<CostVersionVo>> costVersions(@RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(CostVersionVo.ofList(sourceTabService.costVersions(sourceNo)), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/cost-version")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_COST_WRITE)
    public Result<Void> saveCost(@RequestBody SourceTabService.CostCommand command) {
        requirePlatform();
        sourceTabService.saveCost(command);
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    /** 容量预占验证入口（平台运维/压测用），实际下单在 trade 内调用服务方法。 */
    @Operation(summary = "容量预占验证")
    @PostMapping("/v1/admin/source/reserve")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CAPACITY_RESERVE)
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

    // ===== §4.12.2 号源级凭证管理 =====
    // 响应只能含末 4 位 / 到期日 / 状态；任何接口都不得返回明文密钥（§4.12.2 硬规则 2）。

    /**
     * 新建或轮换号源凭证。
     *
     * <p>新版本先落 {@code PENDING}，由 {@code /credential/activate} 显式切流；
     * 双版本并存满足"轮换时旧凭证 ACTIVE、新凭证 PENDING"（§4.12.2 硬规则 4）。</p>
     */
    @Operation(summary = "号源凭证新建/轮换")
    @PostMapping("/v1/admin/source/credential")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CREDENTIAL_WRITE)
    public Result<com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialView> rotateCredential(
            @RequestBody CredentialRotateRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.sourceNo() == null
                || request.channelCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(credentialService.rotate(new com.pay.milipay.contracts.channel.ChannelCredentialApi
                        .RotateCommand(request.tenantId(), request.sourceNo(), request.channelCode(),
                        request.spMchId(), request.subMchId(), request.spAppId(), request.subAppId(),
                        request.appId(), request.appAuthToken(), request.apiV3Key(),
                        request.privateKeyPem(), request.publicKeyPem(), request.appCertSn(),
                        request.rootCertSn(), request.serialNo(), request.partnerMode(),
                        request.expireAt(), request.effectiveFrom(), request.approvedBy(),
                        request.opNo(), request.remark(),
                        request.env(), request.wxPublicKeyId(), request.signMode(),
                        request.appPublicCertPem(), request.alipayPublicCertPem(),
                        request.alipayRootCertPem(), request.v2ApiKey(),
                        request.clientCertPem())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 切流：把指定凭证版本置 ACTIVE，其余置 RETIRED（旧版本保留 180 天备查）。 */
    @Operation(summary = "号源凭证切流")
    @PostMapping("/v1/admin/source/credential/activate")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CREDENTIAL_ACTIVATE)
    public Result<com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialView> activateCredential(
            @RequestBody CredentialActivateRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.sourceNo() == null
                || request.credentialVersion() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialView view =
                credentialService.activate(request.tenantId(), request.sourceNo(),
                        request.credentialVersion());
        // 缓存 key 含 credential_version，切流后新请求自然命中新实例；
        // 旧实例不可达并由工厂的有界淘汰回收，无需跨模块持有工厂引用（§4.12.4）。
        // §4.12.4 TTL ≤ 10 分钟：适配器工厂在 pay-shared/pay-adapters（本批次只读，不改共享模块），
        // 当前实现靠"轮换主动失效 + 有界淘汰"而非 TTL；补 TTL 需工厂属主修改，已登记跨模块事项。
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    /** 号源全部凭证版本（只返回末 4 位/到期日/状态，永不返回明文）。 */
    @Operation(summary = "号源凭证版本列表")
    @GetMapping("/v1/admin/source/credential/list")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CREDENTIAL_LIST)
    public Result<List<com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialView>>
            listCredentials(@RequestParam("tenant_id") String tenantId,
                            @RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(credentialService.listBySource(tenantId, sourceNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 到期预警：30 天内到期的凭证，供运维巡检（§4.12.2 硬规则 5）。 */
    @Operation(summary = "号源凭证到期预警")
    @GetMapping("/v1/admin/source/credential/expiring")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_CREDENTIAL_EXPIRING)
    public Result<List<com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialView>>
            expiringCredentials(@RequestParam("tenant_id") String tenantId,
                                @RequestParam(name = "days", defaultValue = "30") int days) {
        requirePlatform();
        return Result.ok(credentialService.expiringWithin(tenantId, days),
                TraceContext.requestId(), TraceContext.traceId());
    }

    public record CredentialRotateRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("source_no") String sourceNo,
            @JsonProperty("channel_code") String channelCode,
            @JsonProperty("sp_mch_id") String spMchId,
            @JsonProperty("sub_mch_id") String subMchId,
            @JsonProperty("sp_app_id") String spAppId,
            @JsonProperty("sub_app_id") String subAppId,
            @JsonProperty("app_id") String appId,
            @JsonProperty("app_auth_token") String appAuthToken,
            @JsonProperty("api_v3_key") String apiV3Key,
            @JsonProperty("private_key_pem") String privateKeyPem,
            @JsonProperty("public_key_pem") String publicKeyPem,
            @JsonProperty("app_cert_sn") String appCertSn,
            @JsonProperty("root_cert_sn") String rootCertSn,
            @JsonProperty("serial_no") String serialNo,
            @JsonProperty("partner_mode") Boolean partnerMode,
            @JsonProperty("expire_at") java.time.LocalDateTime expireAt,
            @JsonProperty("effective_from") java.time.LocalDateTime effectiveFrom,
            @JsonProperty("approved_by") String approvedBy,
            @JsonProperty("op_no") String opNo,
            @JsonProperty("remark") String remark,
            // M03：微信支付公钥 ID（PUB_KEY_ID_…）与签名模式（PUB_KEY / CERT）
            @JsonProperty("wx_public_key_id") String wxPublicKeyId,
            @JsonProperty("sign_mode") String signMode,
            // F16：支付宝证书模式三张证书（PEM）
            @JsonProperty("app_public_cert_pem") String appPublicCertPem,
            @JsonProperty("alipay_public_cert_pem") String alipayPublicCertPem,
            @JsonProperty("alipay_root_cert_pem") String alipayRootCertPem,
            // S13：微信付款码 V2 凭证（APIv2 密钥 32 字节 + 商户 API 证书 PEM）
            @JsonProperty("v2_api_key") String v2ApiKey,
            @JsonProperty("client_cert_pem") String clientCertPem,
            // M06：凭据适用环境（LOCAL/SANDBOX/PROD），未给按 PROD
            @JsonProperty("env") String env) {
    }

    public record CredentialActivateRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("source_no") String sourceNo,
            @JsonProperty("credential_version") String credentialVersion,
            @JsonProperty("channel_code") String channelCode,
            @JsonProperty("partner_mode") Boolean partnerMode) {
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
