package com.pay.milipay.govern.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.govern.CancellationGateApi;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.domain.lifecycle.MerchantSignover;
import com.pay.milipay.govern.service.SignoverService;
import com.pay.milipay.govern.service.TenantLifecycleService;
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
 * §5.5.6 / §5.5.9 / §14.2（B-20）治理入口：六闸校验、转签、停机档位。
 *
 * <p>六闸的"数据从哪来"由 {@link CancellationGateApi} 在治理域跨域查库解决（P0-22）；
 * 请求体里的 gates 仅为前端兼容保留，不再作为判定依据。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LifecycleAdminController {

    private final SignoverService signoverService;
    private final TenantLifecycleService lifecycleService;
    private final CancellationGateApi cancellationGateApi;

    public LifecycleAdminController(SignoverService signoverService,
                                    TenantLifecycleService lifecycleService,
                                    CancellationGateApi cancellationGateApi) {
        this.signoverService = signoverService;
        this.lifecycleService = lifecycleService;
        this.cancellationGateApi = cancellationGateApi;
    }

    /** 六闸校验请求：{@code gates} 仅为前端兼容保留，服务端不再采信（P0-22）。 */
    public record CancellationCheckRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("gates") List<GateItem> gates) {
    }

    /** 单闸提交项（已废弃：客户端传入的 passed 不再作为判定依据）。 */
    public record GateItem(
            @JsonProperty("gate") int gate,
            @JsonProperty("passed") boolean passed,
            @JsonProperty("items") List<String> items,
            @JsonProperty("note") String note) {
    }

    /** 六闸校验结论。 */
    public record CancellationCheckVo(boolean allowed, String summary,
                                      List<GateVo> results) {

        static CancellationCheckVo of(CancellationGateApi.Verdict verdict) {
            List<GateVo> list = verdict.gates().stream().map(GateVo::of).toList();
            return new CancellationCheckVo(verdict.allowed(), verdict.summary(), list);
        }
    }

    /** 单闸结论视图。 */
    public record GateVo(int gate, String label, boolean passed, List<String> items,
                         String note) {

        static GateVo of(CancellationGateApi.GateVerdict result) {
            return new GateVo(result.gate(), result.label(), result.passed(),
                    result.items(), result.note());
        }
    }

    /**
     * 注销六闸校验（不执行注销，只判定）。
     *
     * <p>P0-22：六闸必须由服务端跨域查库求值。请求体里的 {@code gates[].passed}
     * 一律忽略——传 true 即通过等于没有闸门。</p>
     */
    @PostMapping("/v1/admin/govern/tenants/cancellation-check")
    @RequirePermission(PermissionCodes.SAAS_TENANT_CANCEL_CHECK)
    public Result<CancellationCheckVo> checkCancellation(
            @RequestBody CancellationCheckRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户必填");
        }
        CancellationGateApi.Verdict verdict = cancellationGateApi.evaluate(
                CancellationGateApi.SUBJECT_TENANT, request.tenantId(), request.tenantId());
        return ok(CancellationCheckVo.of(verdict));
    }

    /** 转签单创建（六条规则在 domain 层校验）。 */
    public record SignoverCreateRequest(
            @JsonProperty("signover_no") String signoverNo,
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("mch_no") String mchNo,
            @JsonProperty("origin_sp_no") String originSpNo,
            @JsonProperty("new_sp_no") String newSpNo,
            @JsonProperty("new_source_no") String newSourceNo,
            @JsonProperty("new_sub_mch_no") String newSubMchNo,
            @JsonProperty("confirmations") List<ConfirmationItem> confirmations,
            @JsonProperty("in_flight_owner") String inFlightOwner,
            @JsonProperty("force") boolean force) {
    }

    public record ConfirmationItem(
            @JsonProperty("party") String party,
            @JsonProperty("confirmed") boolean confirmed,
            @JsonProperty("reject_note") String rejectNote) {
    }

    public record SignoverCompleteRequest(
            @JsonProperty("signover_no") String signoverNo,
            @JsonProperty("approval_no") String approvalNo) {
    }

    @PostMapping("/v1/admin/govern/signover/create")
    @RequirePermission(PermissionCodes.SAAS_TENANT_SIGNOVER_CREATE)
    public Result<SignoverService.SignoverView> createSignover(
            @RequestBody SignoverCreateRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        List<MerchantSignover.Confirmation> confirmations = request.confirmations() == null
                ? List.of()
                : request.confirmations().stream()
                        .filter(c -> c != null)
                        .map(c -> new MerchantSignover.Confirmation(
                                MerchantSignover.Party.valueOf(c.party()), c.confirmed(),
                                c.rejectNote()))
                        .toList();
        MerchantSignover.Request domainRequest = new MerchantSignover.Request(
                request.tenantId(), request.mchNo(), request.originSpNo(), request.newSpNo(),
                request.newSourceNo(), request.newSubMchNo(), confirmations,
                request.inFlightOwner(), request.force());
        return ok(signoverService.create(request.signoverNo(), domainRequest, operator()));
    }

    @PostMapping("/v1/admin/govern/signover/complete")
    @RequirePermission(PermissionCodes.SAAS_TENANT_SIGNOVER_COMPLETE)
    public Result<SignoverService.SignoverView> completeSignover(
            @RequestBody SignoverCompleteRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(signoverService.complete(request.signoverNo(), request.approvalNo(), operator()));
    }

    @GetMapping("/v1/admin/govern/signover/list")
    @RequirePermission(PermissionCodes.SAAS_TENANT_SIGNOVER_LIST)
    public Result<List<SignoverService.SignoverView>> listSignover(
            @RequestParam(name = "origin_sp_no") String originSpNo,
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return ok(signoverService.listByOriginSp(originSpNo, status));
    }

    /** 服务商清退前置（第 1717 行）。 */
    @GetMapping("/v1/admin/govern/signover/clearance-check")
    @RequirePermission(PermissionCodes.SAAS_TENANT_SIGNOVER_CLEAR)
    public Result<String> clearanceCheck(@RequestParam(name = "origin_sp_no") String originSpNo) {
        requirePlatform();
        signoverService.assertClearanceAllowed(originSpNo);
        return ok("可清退：无未完成转签");
    }

    /** 停机档位（§14.2）。 */
    @GetMapping("/v1/admin/govern/tenants/degrade")
    @RequirePermission(PermissionCodes.SAAS_TENANT_DEGRADE_READ)
    public Result<TenantLifecycleService.DegradeView> degrade(
            @RequestParam(name = "tenant_id") String tenantId) {
        requirePlatform();
        return ok(lifecycleService.currentDegrade(tenantId));
    }

    public record DegradeApplyRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("overdue_days") long overdueDays,
            @JsonProperty("manual_confirmed") boolean manualConfirmed) {
    }

    @PostMapping("/v1/admin/govern/tenants/degrade")
    @RequirePermission(PermissionCodes.SAAS_TENANT_DEGRADE_APPLY)
    public Result<TenantLifecycleService.DegradeView> applyDegrade(
            @RequestBody DegradeApplyRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(lifecycleService.applyDegrade(request.tenantId(), request.overdueDays(),
                request.manualConfirmed(), operator()));
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }

    private static String operator() {
        TokenClaims claims = SecurityContext.claims();
        return claims == null ? "system" : String.valueOf(claims.accountId());
    }

    private static <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
