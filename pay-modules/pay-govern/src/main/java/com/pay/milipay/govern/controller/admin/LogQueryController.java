package com.pay.milipay.govern.controller.admin;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.service.LogQueryService;
import com.pay.milipay.govern.service.LogQueryService.Category;
import com.pay.milipay.govern.service.LogQueryService.ChainCheck;
import com.pay.milipay.govern.service.LogQueryService.LogEntry;
import com.pay.milipay.govern.service.LogQueryService.LogPage;
import com.pay.milipay.govern.service.LogQueryService.TraceView;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 日志中心管理端（§15.6 / AUD-16 / B-07）。
 *
 * <p>权限口径：审计岗可查全平台；租户管理员只能查自家（tenantId 强制取自令牌）。
 * <b>跨租户查询本身再记一条审计</b>（§15.6.2），由 {@code auditCrossTenantQuery} 负责。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LogQueryController {

    private final LogQueryService service;

    public LogQueryController(LogQueryService service) {
        this.service = service;
    }

    /**
     * 统一检索。9 类日志共用同一组条件（§15.6.2），不各造一套。
     *
     * @param category  op / login / api / access / route_decision / act_as / view_as / export
     *                  / channel_api（V103 渠道交互）/ security（V103 安全事件）
     * @param tenantId  租户；平台审计岗可留空查全平台，租户管理员留空 = 自动取自家
     */
    @GetMapping("/v1/admin/logs/{category}")
    @RequirePermission(PermissionCodes.GOV_AUDIT_LOG_SEARCH)
    public Result<PageResult<LogEntry>> search(
            @PathVariable("category") String category,
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "operator", required = false) String operator,
            @RequestParam(name = "module", required = false) String module,
            @RequestParam(name = "action", required = false) String action,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "result", required = false) String result,
            @RequestParam(name = "merchant_no", required = false) String merchantNo,
            @RequestParam(name = "service_provider_no", required = false) String serviceProviderNo,
            @RequestParam(name = "business_no", required = false) String businessNo,
            @RequestParam(name = "trace_id", required = false) String traceId,
            @RequestParam(name = "client_ip", required = false) String clientIp,
            @RequestParam(name = "from", required = false) LocalDateTime from,
            @RequestParam(name = "to", required = false) LocalDateTime to,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        TokenClaims claims = requireAuditOrTenantAdmin();
        Category resolved = parseCategory(category);
        // S09 收尾：渠道交互/安全事件日志按类别绑定独立查询码（其余类别沿用原码）
        requireCategoryPermission(claims, resolved);
        String effectiveTenant = resolveTenant(claims, tenantId);
        if (isCrossTenant(claims, effectiveTenant)) {
            // §15.6.2：跨租户查询本身再记一条审计
            auditCrossTenantQuery(claims, resolved, effectiveTenant);
        }
        LogPage pageResult = service.search(new LogQueryService.SearchCommand(resolved,
                effectiveTenant, operator, module, action, keyword, result, from, to, page, size,
                merchantNo, serviceProviderNo, businessNo, traceId, clientIp));
        return Result.ok(new PageResult<>(pageResult.list(), pageResult.total(), pageResult.hasMore()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 单条详情；"查看明文"是独立动作，展开即再记一条日志（§15.6.2 末段）。 */
    @GetMapping("/v1/admin/logs/{category}/detail")
    @RequirePermission(PermissionCodes.GOV_AUDIT_LOG_DETAIL)
    public Result<LogEntry> detail(@PathVariable("category") String category,
                                   @RequestParam("id") Long id,
                                   @RequestParam(name = "tenant_id", required = false) String tenantId) {
        TokenClaims claims = requireAuditOrTenantAdmin();
        Category resolved = parseCategory(category);
        // S09 收尾：明细同样按类别绑定独立查询码
        requireCategoryPermission(claims, resolved);
        String effectiveTenant = resolveTenant(claims, tenantId);
        boolean platform = claims.dataScope() == DataScope.PLATFORM;
        if (isCrossTenant(claims, effectiveTenant)) {
            auditCrossTenantQuery(claims, resolved, effectiveTenant);
        }
        return Result.ok(service.detail(resolved, id, effectiveTenant, platform),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** traceId 链路视图：按时间轴展示一次请求从入口到落库的全部节点。 */
    @GetMapping("/v1/admin/logs/trace/{traceId}")
    @RequirePermission(PermissionCodes.GOV_AUDIT_LOG_TRACE)
    public Result<TraceView> trace(@PathVariable("traceId") String traceId,
                                   @RequestParam(name = "tenant_id", required = false) String tenantId) {
        TokenClaims claims = requireAuditOrTenantAdmin();
        String effectiveTenant = resolveTenant(claims, tenantId);
        boolean platform = claims.dataScope() == DataScope.PLATFORM;
        if (isCrossTenant(claims, effectiveTenant)) {
            auditCrossTenantQuery(claims, Category.OP, effectiveTenant);
        }
        return Result.ok(service.trace(traceId, platform ? effectiveTenant : claims.tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 哈希链校验（§15.6.4）：返回是否完整与首个断点 log_no。 */
    @GetMapping("/v1/admin/logs/chain/verify")
    @RequirePermission(PermissionCodes.GOV_AUDIT_LOG_CHAIN_VERIFY)
    public Result<ChainCheck> verifyChain(@RequestParam("tenant_id") String tenantId,
                                          @RequestParam(name = "from_log_no", defaultValue = "1") long fromLogNo,
                                          @RequestParam(name = "limit", defaultValue = "1000") int limit) {
        requirePlatformAudit();
        return Result.ok(service.verifyChain(tenantId, fromLogNo, limit),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 类别枚举（前端下拉用），避免前端硬编码字符串。 */
    @GetMapping("/v1/admin/logs/categories")
    @RequirePermission(PermissionCodes.GOV_AUDIT_LOG_CATEGORIES)
    public Result<List<String>> categories() {
        requireAuditOrTenantAdmin();
        return Result.ok(java.util.Arrays.stream(Category.values()).map(Enum::name).toList(),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private static Category parseCategory(String category) {
        if (category == null || category.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "日志类别必填");
        }
        try {
            return Category.valueOf(category.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "未知日志类别: " + category);
        }
    }

    /**
     * S09 收尾：日志中心按类别绑定独立查询码——
     * CHANNEL_API → gov.audit.log.channelread；SECURITY → gov.audit.log.securityread；
     * 其余类别沿用 gov.audit.log.search/detail 原码。权限码由 AuthGuardFilter 请求期
     * 回填进 claims.permissions，实时比对（不信任令牌快照）。
     */
    private static void requireCategoryPermission(TokenClaims claims, Category category) {
        String required;
        if (category == Category.CHANNEL_API || category == Category.CHANNEL_INTERACTION
                || category == Category.QUERY_TRACE || category == Category.CALLBACK) {
            required = PermissionCodes.GOV_AUDIT_LOG_CHANNELREAD;
        } else if (category == Category.SECURITY) {
            required = PermissionCodes.GOV_AUDIT_LOG_SECURITYREAD;
        } else {
            return;
        }
        if (claims.permissions() == null || !claims.permissions().contains(required)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "缺少权限: " + required);
        }
    }

    /** 平台审计岗可查全平台；租户管理员强制收窄到自家租户。 */
    private static String resolveTenant(TokenClaims claims, String requestedTenant) {
        if (claims.dataScope() == DataScope.PLATFORM) {
            return requestedTenant;
        }
        return claims.tenantId();
    }

    private static boolean isCrossTenant(TokenClaims claims, String effectiveTenant) {
        return claims.dataScope() == DataScope.PLATFORM
                && (effectiveTenant == null || effectiveTenant.isBlank());
    }

    private void auditCrossTenantQuery(TokenClaims claims, Category category, String tenant) {
        // 只写链，不改业务数据；失败不阻断查询（审计写入失败由告警兜底）
        try {
            String auditTenant = tenant == null || tenant.isBlank() ? "0" : tenant;
            service.appendOpLog(auditTenant, claims.accountId(), "LOG_CENTER",
                    "CROSS_TENANT_QUERY", category.name(),
                    null, "{\"category\":\"" + category.name() + "\",\"tenant\":\""
                            + (tenant == null ? "ALL" : tenant) + "\"}",
                    TraceContext.traceId());
        } catch (RuntimeException ignored) {
            // 审计写失败不能让"查日志"失败，但必须留告警痕迹（见报告【遗留】）
        }
    }

    private TokenClaims requireAuditOrTenantAdmin() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private TokenClaims requirePlatformAudit() {
        TokenClaims claims = requireAuditOrTenantAdmin();
        if (claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
