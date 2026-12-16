package com.pay.milipay.govern.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.govern.ExportDataApi;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.controller.dto.BillExportRequest;
import com.pay.milipay.govern.controller.dto.ExportTaskVo;
import com.pay.milipay.govern.controller.dto.SettleExportRequest;
import com.pay.milipay.govern.controller.dto.TenantExportRequest;
import com.pay.milipay.govern.controller.dto.TradeExportRequest;
import com.pay.milipay.govern.service.ExportDispatch;
import com.pay.milipay.govern.service.ExportTaskService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 OP 导出（02/12 §8、26 T-111/T-112）。
 *
 * <p>跨域数据只经 {@link ExportDataApi} 端口读取；导出任务编排归 pay-govern。</p>
 */
@RestController
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ExportAdminController {

    private final ExportTaskService exportService;
    private final List<ExportDataApi> providers;

    /** §15.6.1/§15.6.4：日志导出走统一导出中心；未装配（单测）时该入口返回依赖不可用。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.govern.service.LogQueryService logQueryService;

    public ExportAdminController(ExportTaskService exportService, List<ExportDataApi> providers) {
        this.exportService = exportService;
        this.providers = providers;
    }

    @PostMapping("/v1/admin/trade/orders/export")
    @RequirePermission(PermissionCodes.TRADE_ORDER_EXPORT)
    public Result<ExportTaskVo> exportTrade(@RequestBody TradeExportRequest request) {
        TokenClaims claims = requirePlatform();
        TradeExportRequest filters = request == null ? new TradeExportRequest(null, null, null, null) : request;
        Map<String, Object> map = filters(filters.tenantId(), filters.status(), filters.mchNo(), null, filters.payNo());
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, ExportDataApi.TRADE, filters.tenantId(), toJson(filters), claims.accountId(), null, limit -> rows(ExportDataApi.TRADE, map, limit))));
    }

    @PostMapping("/v1/admin/settle/orders/export")
    @RequirePermission(PermissionCodes.FINANCE_SETTLEMENT_EXPORT)
    public Result<ExportTaskVo> exportSettle(@RequestBody SettleExportRequest request) {
        TokenClaims claims = requirePlatform();
        SettleExportRequest filters = request == null ? new SettleExportRequest(null, null, null) : request;
        Map<String, Object> map = filters(filters.tenantId(), filters.status(), null, filters.period(), null);
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, ExportDataApi.SETTLE, filters.tenantId(), toJson(filters), claims.accountId(), null, limit -> rows(ExportDataApi.SETTLE, map, limit))));
    }

    @PostMapping("/v1/admin/govern/tenants/export")
    @RequirePermission(PermissionCodes.SAAS_TENANT_EXPORT)
    public Result<ExportTaskVo> exportTenants(@RequestBody(required = false) TenantExportRequest request) {
        TokenClaims claims = requirePlatform();
        String status = request == null ? null : request.status();
        Map<String, Object> map = filters(null, status, null, null, null);
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, ExportDataApi.TENANTS, null, toJson(request), claims.accountId(), null, limit -> rows(ExportDataApi.TENANTS, map, limit))));
    }

    @PostMapping("/v1/admin/govern/saas/bills/export")
    @RequirePermission(PermissionCodes.SAAS_BILL_EXPORT)
    public Result<ExportTaskVo> exportBills(@RequestBody(required = false) BillExportRequest request) {
        TokenClaims claims = requirePlatform();
        BillExportRequest filters = request == null ? new BillExportRequest(null, null) : request;
        Map<String, Object> map = filters(filters.tenantId(), null, null, filters.period(), null);
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, ExportDataApi.BILLS, filters.tenantId(), toJson(filters), claims.accountId(), null, limit -> rows(ExportDataApi.BILLS, map, limit))));
    }

    @PostMapping("/v1/admin/govern/saas/renewals/export")
    @RequirePermission(PermissionCodes.SAAS_RENEWAL_EXPORT)
    public Result<ExportTaskVo> exportRenewals() {
        TokenClaims claims = requirePlatform();
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, ExportDataApi.RENEWALS, null, "{}", claims.accountId(), null, limit -> rows(ExportDataApi.RENEWALS, Map.of(), limit))));
    }

    @PostMapping("/v1/admin/channel/export")
    @RequirePermission(PermissionCodes.CHANNEL_CHANNEL_EXPORT)
    public Result<ExportTaskVo> exportChannels() {
        TokenClaims claims = requirePlatform();
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, ExportDataApi.CHANNELS, null, "{}", claims.accountId(), null, limit -> rows(ExportDataApi.CHANNELS, Map.of(), limit))));
    }

    @PostMapping("/v1/admin/source/export")
    @RequirePermission(PermissionCodes.CHANNEL_SOURCE_EXPORT)
    public Result<ExportTaskVo> exportSources(
            @RequestParam(name = "channel_code", required = false) String channelCode) {
        TokenClaims claims = requirePlatform();
        Map<String, Object> map = filters(null, null, null, null, null);
        if (channelCode != null) map.put("channel_code", channelCode);
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, ExportDataApi.SOURCES, null, toJson(map), claims.accountId(), null, limit -> rows(ExportDataApi.SOURCES, map, limit))));
    }

    @PostMapping("/v1/admin/sp/export")
    @RequirePermission(PermissionCodes.SP_PROFILE_EXPORT)
    public Result<ExportTaskVo> exportServiceProviders(
            @RequestParam(name = "status", required = false) String status) {
        TokenClaims claims = requirePlatform();
        Map<String, Object> map = filters(null, status, null, null, null);
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, ExportDataApi.SERVICE_PROVIDERS, null, toJson(map), claims.accountId(), null, limit -> rows(ExportDataApi.SERVICE_PROVIDERS, map, limit))));
    }

    /**
     * §4.10.5：号源分配关系导出（仅供平台；记录用途与审批由导出审计统一承担）。
     * kind 字符串与 pay-channel 的导出端口约定一致，避免 pay-govern 反向依赖 pay-channel。
     */
    @PostMapping("/v1/admin/source/allocation/export")
    @RequirePermission(PermissionCodes.CHANNEL_ALLOCATION_READ)
    public Result<ExportTaskVo> exportAllocations(
            @RequestParam(name = "source_no", required = false) String sourceNo) {
        TokenClaims claims = requirePlatform();
        Map<String, Object> map = filters(null, null, null, null, null);
        if (sourceNo != null) map.put("source_no", sourceNo);
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, "ALLOCATIONS", null,
                toJson(map), claims.accountId(), null,
                limit -> rows("ALLOCATIONS", map, limit))));
    }

    /** §4.10.5 / §4.12.2：凭证到期清单导出，只含到期日与状态，凭证明文物理排除。 */
    @PostMapping("/v1/admin/source/credential/expiring/export")
    @RequirePermission(PermissionCodes.CHANNEL_CREDENTIAL_EXPIRING)
    public Result<ExportTaskVo> exportExpiringCredentials(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "days", defaultValue = "30") int days) {
        TokenClaims claims = requirePlatform();
        Map<String, Object> map = filters(tenantId, null, null, null, null);
        map.put("days", days);
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService,
                "CREDENTIALS_EXPIRING", tenantId, toJson(map), claims.accountId(), null,
                limit -> rows("CREDENTIALS_EXPIRING", map, limit))));
    }

    /**
     * §15.6.4：日志导出走统一导出中心（用途必填、行数、文件哈希、下载次数、7 天有效）。
     * 条件与列表检索一致；租户管理员只导出自家，平台审计可指定租户或全平台。
     */
    @PostMapping("/v1/admin/export/logs")
    @RequirePermission(PermissionCodes.GOV_AUDIT_LOG_SEARCH)
    public Result<ExportTaskVo> exportLogs(@RequestBody(required = false) Map<String, Object> request) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        if (logQueryService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "日志检索服务未装配");
        }
        Map<String, Object> filters = request == null ? Map.of() : request;
        String categoryText = text(filters.get("category"));
        com.pay.milipay.govern.service.LogQueryService.Category category;
        try {
            category = com.pay.milipay.govern.service.LogQueryService.Category.valueOf(
                    categoryText == null ? "OP" : categoryText.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "未知日志类别: " + categoryText);
        }
        boolean platform = claims.dataScope() == DataScope.PLATFORM;
        String tenantId = platform ? text(filters.get("tenant_id")) : claims.tenantId();
        // §15.6.2：单次检索 ≤31 天；导出同样收口，超范围由用户分段导出。
        java.time.LocalDateTime to = parseTime(filters.get("to"));
        java.time.LocalDateTime from = parseTime(filters.get("from"));
        if (to == null) {
            to = java.time.LocalDateTime.now();
        }
        if (from == null) {
            from = to.minusDays(7);
        }
        final java.time.LocalDateTime rangeFrom = from;
        final java.time.LocalDateTime rangeTo = to;
        final String scopeTenant = tenantId;
        final String purpose = text(filters.get("purpose")) == null
                ? "日志中心导出" : text(filters.get("purpose"));
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, "LOGS",
                tenantId, toJson(filters), claims.accountId(), purpose,
                limit -> exportLogRows(category, scopeTenant, filters, rangeFrom, rangeTo,
                        limit))));
    }

    /** 分页拉取日志并转成 CSV 行；字段与列表一致，敏感值已在服务层脱敏。 */
    private List<Map<String, Object>> exportLogRows(
            com.pay.milipay.govern.service.LogQueryService.Category category, String tenantId,
            Map<String, Object> filters, java.time.LocalDateTime from, java.time.LocalDateTime to,
            int limit) {
        int pageSize = 200;
        int max = Math.min(Math.max(limit, 1), 10_000);
        java.util.List<Map<String, Object>> rows = new java.util.ArrayList<>();
        int page = 1;
        while (rows.size() < max) {
            com.pay.milipay.govern.service.LogQueryService.LogPage result =
                    logQueryService.search(new com.pay.milipay.govern.service.LogQueryService
                            .SearchCommand(category, tenantId, text(filters.get("operator")),
                            text(filters.get("module")), text(filters.get("action")),
                            text(filters.get("keyword")), text(filters.get("result")),
                            from, to, page, pageSize, text(filters.get("merchant_no")),
                            text(filters.get("service_provider_no")),
                            text(filters.get("business_no")), text(filters.get("trace_id")),
                            text(filters.get("client_ip"))));
            if (result.list().isEmpty()) {
                break;
            }
            for (com.pay.milipay.govern.service.LogQueryService.LogEntry entry : result.list()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("occurred_at", entry.occurredAt());
                row.put("category", category.name());
                row.put("tenant_id", entry.tenantId());
                row.put("operator", entry.operator());
                row.put("module", entry.module());
                row.put("action", entry.action());
                row.put("business_no", entry.bizNo() == null ? entry.targetRef() : entry.bizNo());
                row.put("channel_code", entry.channelCode());
                row.put("amount", entry.amount());
                row.put("result", entry.result());
                row.put("cost_ms", entry.costMs());
                row.put("trace_id", entry.traceId());
                row.put("client_ip", entry.clientIp());
                rows.add(row);
                if (rows.size() >= max) {
                    break;
                }
            }
            if (result.list().size() < pageSize) {
                break;
            }
            page++;
        }
        return rows;
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static java.time.LocalDateTime parseTime(Object value) {
        String text = text(value);
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return java.time.LocalDateTime.parse(text);
        } catch (java.time.format.DateTimeParseException e) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "时间格式非法: " + text);
        }
    }

    @PostMapping("/v1/admin/mch/export")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_EXPORT)
    public Result<ExportTaskVo> exportMerchants(
            @RequestParam(name = "status", required = false) String status) {
        TokenClaims claims = requirePlatform();
        Map<String, Object> map = filters(null, status, null, null, null);
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, ExportDataApi.MERCHANTS, null, toJson(map), claims.accountId(), null, limit -> rows(ExportDataApi.MERCHANTS, map, limit))));
    }

    @PostMapping("/v1/admin/dm/export")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_EXPORT)
    public Result<ExportTaskVo> exportDirectMerchants(
            @RequestParam(name = "status", required = false) String status) {
        TokenClaims claims = requirePlatform();
        Map<String, Object> map = filters(null, status, null, null, null);
        return submitted(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService, ExportDataApi.DIRECT_MERCHANTS, null, toJson(map), claims.accountId(), null, limit -> rows(ExportDataApi.DIRECT_MERCHANTS, map, limit))));
    }

    @GetMapping("/v1/admin/export/{exportNo}")
    @RequirePermission(PermissionCodes.EXPORT_TASK_READ)
    public Result<ExportTaskVo> task(@PathVariable("exportNo") String exportNo) {
        requirePlatform();
        return Result.ok(ExportTaskVo.of(exportService.find(exportNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/export/{exportNo}/download")
    @RequirePermission(PermissionCodes.EXPORT_TASK_DOWNLOAD)
    public ResponseEntity<Resource> download(@PathVariable("exportNo") String exportNo) {
        requirePlatform();
        Path file = exportService.requireFile(exportNo);
        String fileName = exportService.fileName(exportNo);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName).build().toString())
                .body(new FileSystemResource(file));
    }

    private List<Map<String, Object>> rows(String kind, Map<String, Object> filters) {
        return rows(kind, filters, 10000);
    }

    /** 带 limit 的加载：{@link ExportDispatch#dispatchProbed} 用它做 5000 行阈值探测。 */
    private List<Map<String, Object>> rows(String kind, Map<String, Object> filters, int limit) {
        return providers.stream().filter(p -> p.supports(kind)).findFirst()
                .orElseThrow(() -> new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                        "导出数据端口未就绪: " + kind))
                .rows(kind, filters, limit);
    }

    private Result<ExportTaskVo> submitted(ExportTaskVo task) {
        return Result.ok(task, TraceContext.requestId(), TraceContext.traceId());
    }

    private static Map<String, Object> filters(String tenantId, String status, String mchNo, String period, String payNo) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (tenantId != null) map.put("tenantId", tenantId);
        if (status != null) map.put("status", status);
        if (mchNo != null) map.put("mchNo", mchNo);
        if (period != null) map.put("period", period);
        if (payNo != null) map.put("payNo", payNo);
        return map;
    }

    private String toJson(Object value) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return "{}";
        }
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}

