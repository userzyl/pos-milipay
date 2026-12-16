package com.pay.milipay.govern.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.govern.controller.dto.SaasSubscriptionVo;
import com.pay.milipay.govern.controller.dto.SaasUsageVo;
import com.pay.milipay.govern.controller.dto.SaasBillVo;
import com.pay.milipay.govern.controller.dto.SaasBillAdjustVo;
import com.pay.milipay.govern.controller.dto.TicketVo;
import com.pay.milipay.govern.controller.dto.AlertRecordVo;
import com.pay.milipay.govern.controller.dto.ApprovalOrderVo;
import com.pay.milipay.govern.controller.dto.ConfigItemVo;
import com.pay.milipay.govern.controller.dto.SaasPlanVo;
import com.pay.milipay.govern.controller.dto.SaasPlanRequest;
import com.pay.milipay.govern.controller.dto.TenantLifecycleVo;
import com.pay.milipay.govern.controller.dto.SaasEntitlementVo;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.govern.service.GovernQueryService;
import com.pay.milipay.govern.service.TicketAlertService;
import com.pay.milipay.govern.service.SaasService;
import com.pay.milipay.govern.service.ApprovalService;
import com.pay.milipay.isolation.context.DataScope;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.pay.milipay.govern.controller.dto.*;

/** 治理域管理查询（P2-12）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class GovernAdminController {

    public record ApprovalDecisionRequest(@JsonProperty("approval_no") String approvalNo,
                                          @JsonProperty("decision") String decision,
                                          @JsonProperty("comment") String comment) {
    }

    public record TenantCloseRequest(@JsonProperty("tenant_id") String tenantId,
                                     @JsonProperty("approval_no") String approvalNo) {
    }

    public record TenantCreateRequest(@JsonProperty("tenant_id") String tenantId,
                                      @JsonProperty("tenant_name") String tenantName,
                                      @JsonProperty("tenant_type") String tenantType,
                                      @JsonProperty("plan_no") String planNo,
                                      @JsonProperty("contact_name") String contactName,
                                      @JsonProperty("contact_mobile") String contactMobile,
                                      @JsonProperty("account_count") Integer accountCount,
                                      @JsonProperty("expire_at") java.time.LocalDateTime expireAt,
                                      @JsonProperty("trial_end") java.time.LocalDateTime trialEnd,
                                      @JsonProperty("onboard_channel") String onboardChannel,
                                      @JsonProperty("owner_staff") String ownerStaff,
                                      @JsonProperty("remark") String remark) {
        public GovernQueryService.TenantSaveCommand toCommand(String operator) {
            return new GovernQueryService.TenantSaveCommand(tenantId, tenantName, tenantType, planNo,
                    contactName, contactMobile, accountCount, expireAt, trialEnd, onboardChannel,
                    ownerStaff, remark, operator);
        }
    }

    public record TenantUpdateRequest(@JsonProperty("tenant_id") String tenantId,
                                      @JsonProperty("tenant_name") String tenantName,
                                      @JsonProperty("tenant_type") String tenantType,
                                      @JsonProperty("plan_no") String planNo,
                                      @JsonProperty("contact_name") String contactName,
                                      @JsonProperty("contact_mobile") String contactMobile,
                                      @JsonProperty("account_count") Integer accountCount,
                                      @JsonProperty("expire_at") java.time.LocalDateTime expireAt,
                                      @JsonProperty("trial_end") java.time.LocalDateTime trialEnd,
                                      @JsonProperty("onboard_channel") String onboardChannel,
                                      @JsonProperty("owner_staff") String ownerStaff,
                                      @JsonProperty("remark") String remark) {
        public GovernQueryService.TenantSaveCommand toCommand(String operator) {
            return new GovernQueryService.TenantSaveCommand(tenantId, tenantName, tenantType, planNo,
                    contactName, contactMobile, accountCount, expireAt, trialEnd, onboardChannel,
                    ownerStaff, remark, operator);
        }
    }

    public record TenantDeleteRequest(@JsonProperty("tenant_id") String tenantId) {
    }

    private final GovernQueryService queryService;
    private final TicketAlertService ticketAlertService;
    private final SaasService saasService;
    private final ApprovalService approvalService;

    public GovernAdminController(GovernQueryService queryService,
                                 TicketAlertService ticketAlertService,
                                 SaasService saasService, ApprovalService approvalService) {
        this.queryService = queryService;
        this.ticketAlertService = ticketAlertService;
        this.saasService = saasService;
        this.approvalService = approvalService;
    }

    @PostMapping("/v1/admin/govern/saas/subscribe")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_SUBSCRIPTION_WRITE)
    public Result<SaasSubscriptionVo> saasSubscribe(@RequestBody SaasSubscribeRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(SaasSubscriptionVo.of(saasService.subscribe(request.tenantId(), request.planNo(),
                java.time.LocalDateTime.now(), request.endAt())));
    }

    @PostMapping("/v1/admin/govern/saas/usage")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_USAGE_WRITE)
    public Result<SaasUsageVo> saasUsage(@RequestBody SaasUsageRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(SaasUsageVo.of(saasService.recordUsage(request.tenantId(), request.period(), request.metric(),
                nz(request.qty()), nz(request.billableQty()), request.ruleVersion())));
    }

    @PostMapping("/v1/admin/govern/saas/bill")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_BILL_WRITE)
    public Result<SaasBillVo> saasBill(@RequestBody SaasBillRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(SaasBillVo.of(saasService.generateBill(request.tenantId(), request.period(),
                request.planNo(), nz(request.discount()), request.adjustNo(), request.dueAt())));
    }

    @PostMapping("/v1/admin/govern/saas/bill/dispute-adjust")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_BILL_ADJUST)
    public Result<SaasBillAdjustVo> saasDispute(@RequestBody SaasDisputeRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(SaasBillAdjustVo.of(saasService.createDisputeAdjust(request.tenantId(), request.billNo(),
                nz(request.amount()), request.reason(), claims.accountId())));
    }

    @PostMapping("/v1/admin/govern/saas/bill/paid")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_BILL_PAID)
    public Result<SaasBillVo> saasBillPaid(@RequestBody SaasBillActionRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(SaasBillVo.of(saasService.markPaid(request.tenantId(), request.billNo())));
    }

    @PostMapping("/v1/admin/govern/saas/bill/void")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_BILL_VOID)
    public Result<SaasBillVo> saasBillVoid(@RequestBody SaasBillActionRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(SaasBillVo.of(saasService.voidBill(request.tenantId(), request.billNo(), request.reason())));
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }

    @GetMapping("/v1/admin/govern/tickets")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.GOV_TICKET_READ)
    public Result<List<TicketVo>> tickets(@RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return ok(TicketVo.ofList(ticketAlertService.tickets(status)));
    }

    @PostMapping("/v1/admin/govern/tickets")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.TICKET_WRITE)
    public Result<TicketVo> createTicket(@RequestBody CreateTicketRequest request) {
        requirePlatform();
        if (request == null || request.ticketType() == null || request.subject() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(TicketVo.of(ticketAlertService.createTicket(request.ticketType(), request.tenantId(),
                request.priority(), request.source(), request.subject())));
    }

    @GetMapping("/v1/admin/govern/alerts")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.GOV_ALERT_READ)
    public Result<List<AlertRecordVo>> alerts(@RequestParam(name = "level", required = false) String level) {
        requirePlatform();
        return ok(AlertRecordVo.ofList(ticketAlertService.alerts(level)));
    }

    @PostMapping("/v1/admin/govern/alerts/ack")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.GOV_ALERT_WRITE)
    public Result<AlertRecordVo> ackAlert(@RequestBody AckAlertRequest request) {
        requirePlatform();
        if (request == null || request.alertNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(AlertRecordVo.of(ticketAlertService.ackAlert(request.alertNo(), request.handler())));
    }

    @PostMapping("/v1/admin/govern/approvals/decide")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.GOV_APPROVAL_WRITE)
    public Result<com.pay.milipay.govern.controller.dto.ApprovalOrderVo> decideApproval(
            @RequestBody ApprovalDecisionRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.approvalNo() == null || request.decision() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(com.pay.milipay.govern.controller.dto.ApprovalOrderVo.of(
                approvalService.decide(request.approvalNo(), claims.accountId(), claims.roles(),
                        request.decision(), request.comment())));
    }

    @GetMapping("/v1/admin/govern/approvals")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.GOV_APPROVAL_READ)
    public Result<List<ApprovalOrderVo>> approvals(
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return ok(ApprovalOrderVo.ofList(queryService.approvals(status)));
    }

    @GetMapping("/v1/admin/govern/configs")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.GOV_CONFIG_READ)
    public Result<List<ConfigItemVo>> configs(
            @RequestParam(name = "scope_type", required = false) String scopeType) {
        requirePlatform();
        return ok(ConfigItemVo.ofList(queryService.configs(scopeType)));
    }

    @GetMapping("/v1/admin/govern/plans")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_PLAN_READ)
    public Result<List<SaasPlanVo>> plans() {
        requirePlatform();
        return ok(SaasPlanVo.ofList(queryService.plans()));
    }

    @GetMapping("/v1/admin/govern/plans/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_PLAN_DETAIL)
    public Result<SaasPlanVo> plan(@RequestParam("plan_no") String planNo) {
        requirePlatform();
        return ok(SaasPlanVo.of(queryService.plan(planNo)));
    }

    @PostMapping("/v1/admin/govern/plans")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_PLAN_WRITE)
    public Result<SaasPlanVo> savePlan(@RequestBody SaasPlanRequest plan) {
        requirePlatform();
        return ok(SaasPlanVo.of(queryService.savePlan(plan.toCommand())));
    }

    /** M-04：租户创建入口（初始 TRIAL）。 */
    @PostMapping("/v1/admin/govern/tenants/create")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_TENANT_CREATE)
    public Result<TenantLifecycleVo> createTenant(@RequestBody TenantCreateRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(TenantLifecycleVo.of(queryService.createTenant(request.toCommand(claims.accountId()))));
    }

    /** 租户管理：修改档案（名称/套餐/联系人/额度/到期时间等）。 */
    @PostMapping("/v1/admin/govern/tenants/update")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_TENANT_UPDATE)
    public Result<TenantLifecycleVo> updateTenant(@RequestBody TenantUpdateRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(TenantLifecycleVo.of(queryService.updateTenant(request.toCommand(claims.accountId()))));
    }

    /** 租户管理：删除租户档案。 */
    @PostMapping("/v1/admin/govern/tenants/delete")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_TENANT_DELETE)
    public Result<Boolean> deleteTenant(@RequestBody TenantDeleteRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(queryService.deleteTenant(request.tenantId()));
    }

    @GetMapping("/v1/admin/govern/tenants")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_TENANT_PAGE)
    public Result<PageResult<TenantLifecycleVo>> tenants(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "plan_no", required = false) String planNo,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return ok(TenantLifecycleVo.ofPage(queryService.tenantPage(tenantId, status, keyword, planNo, page, pageSize)));
    }

    @GetMapping("/v1/admin/govern/tenants/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_TENANT_DETAIL)
    public Result<TenantLifecycleVo> tenant(@RequestParam("tenant_id") String tenantId) {
        requirePlatform();
        return ok(TenantLifecycleVo.of(queryService.tenant(tenantId)));
    }

    @PostMapping("/v1/admin/govern/tenants/close")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_TENANT_CLOSE)
    public Result<TenantLifecycleVo> closeTenant(@RequestBody TenantCloseRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.approvalNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(TenantLifecycleVo.of(queryService.closeTenant(request.tenantId(),
                request.approvalNo(), claims.accountId())));
    }

    @PostMapping("/v1/admin/govern/tenants/status")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_TENANT_STATUS)
    public Result<TenantLifecycleVo> tenantStatus(@RequestBody TenantStatusRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.targetStatus() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(TenantLifecycleVo.of(queryService.changeTenantStatus(request.tenantId(), request.targetStatus(),
                claims.accountId())));
    }

    @GetMapping("/v1/admin/govern/saas/bills")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_BILL_PAGE)
    public Result<PageResult<SaasBillVo>> bills(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "period", required = false) String period,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return ok(SaasBillVo.ofPage(queryService.billPage(tenantId, status, period, page, pageSize)));
    }

    @GetMapping("/v1/admin/govern/saas/bills/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_BILL_DETAIL)
    public Result<SaasBillVo> bill(@RequestParam("tenant_id") String tenantId,
                                   @RequestParam("bill_no") String billNo) {
        requirePlatform();
        return ok(SaasBillVo.of(queryService.bill(tenantId, billNo)));
    }

    @GetMapping("/v1/admin/govern/saas/renewals")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_RENEWAL_PAGE)
    public Result<PageResult<java.util.Map<String, Object>>> renewals(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return ok(queryService.renewalPage(tenantId, page, pageSize));
    }

    @GetMapping("/v1/admin/govern/saas/renewals/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_RENEWAL_DETAIL)
    public Result<java.util.Map<String, Object>> renewal(@RequestParam("tenant_id") String tenantId,
                                                         @RequestParam("sub_no") String subNo) {
        requirePlatform();
        return ok(queryService.renewal(tenantId, subNo));
    }

    @GetMapping("/v1/admin/govern/entitlements")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.SAAS_TENANT_READ)
    public Result<List<SaasEntitlementVo>> entitlements(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(SaasEntitlementVo.ofList(queryService.entitlements(tenantId)));
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
