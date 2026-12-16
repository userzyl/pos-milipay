package com.pay.milipay.merchant.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.service.DirectMerchantService;
import com.pay.milipay.merchant.service.DirectMerchantService.DirectView;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 直连商户管理端（§7.1 / B-09 / AUD-17）。
 *
 * <p>权限：平台运营可建、改、发起停用；平台财务管结算配置；平台风控可停用；
 * <b>服务商完全不可见</b>（§7.1.5）。停用走作业单 {@code /v1/admin/dm/status}。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DirectMerchantAdminController {

    private final DirectMerchantService service;

    /** §7.1.1 ⑤ 账号初始化：复用身份域开通编排；未装配时返回明确错误而不是伪成功。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.ProvisionOwnerApi>
            provisionOwnerApiProvider;

    public DirectMerchantAdminController(DirectMerchantService service) {
        this.service = service;
    }

    public record CreateRequest(@JsonProperty("tenant_id") String tenantId,
                                @JsonProperty("mch_no") String mchNo,
                                @JsonProperty("mch_name") String mchName,
                                @JsonProperty("category_code") String categoryCode,
                                @JsonProperty("channel_code") String channelCode,
                                @JsonProperty("channel_mch_no") String channelMchNo,
                                @JsonProperty("agreement_version") String agreementVersion,
                                @JsonProperty("effective_from") LocalDateTime effectiveFrom,
                                @JsonProperty("expire_at") LocalDateTime expireAt,
                                @JsonProperty("settle_mode") String settleMode,
                                @JsonProperty("combine_pay_enabled") Boolean combinePayEnabled,
                                @JsonProperty("capabilities") List<String> capabilities) {
    }

    public record UpdateRequest(@JsonProperty("tenant_id") String tenantId,
                                @JsonProperty("mch_no") String mchNo,
                                @JsonProperty("mch_name") String mchName,
                                @JsonProperty("category_code") String categoryCode,
                                @JsonProperty("settle_mode") String settleMode,
                                @JsonProperty("combine_pay_enabled") Boolean combinePayEnabled,
                                @JsonProperty("capabilities") List<String> capabilities) {
    }

    public record ReSignRequest(@JsonProperty("tenant_id") String tenantId,
                                @JsonProperty("mch_no") String mchNo,
                                @JsonProperty("channel_mch_no") String channelMchNo,
                                @JsonProperty("agreement_version") String agreementVersion,
                                @JsonProperty("effective_from") LocalDateTime effectiveFrom,
                                @JsonProperty("expire_at") LocalDateTime expireAt) {
    }

    /**
     * 平台新建直连商户：建档 + 签约 + 结算配置 + 能力四合一。
     *
     * <p>结算账户不在本接口（P1-3 / F09）：创建后须走
     * {@code /v1/admin/settle-account/apply}（户名一致性）→ 双人复核 → T+1 生效，
     * 本接口传入的账户字段一律忽略、不落库。</p>
     */
    @PostMapping("/v1/admin/dm/create")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_CREATE)
    public Result<DirectView> create(@RequestBody CreateRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.create(new DirectMerchantService.CreateCommand(
                        request.tenantId(), request.mchNo(), request.mchName(),
                        request.categoryCode(), request.channelCode(), request.channelMchNo(),
                        request.agreementVersion(), request.effectiveFrom(), request.expireAt(),
                        request.settleMode(), null,
                        request.combinePayEnabled(), request.capabilities(), claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/dm/update")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_UPDATE)
    public Result<DirectView> update(@RequestBody UpdateRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.mchNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.update(new DirectMerchantService.UpdateCommand(
                        request.tenantId(), request.mchNo(), request.mchName(),
                        request.categoryCode(), request.settleMode(), null,
                        request.combinePayEnabled(), request.capabilities(), claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 换商户号 = 重新签约；平台不代商户撤销渠道侧商户号（§7.1.4 验收要点 5）。 */
    @PostMapping("/v1/admin/dm/resign")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_RESIGN)
    public Result<DirectView> reSign(@RequestBody ReSignRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.mchNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.reSign(new DirectMerchantService.ReSignCommand(
                        request.tenantId(), request.mchNo(), request.channelMchNo(),
                        request.agreementVersion(), request.effectiveFrom(), request.expireAt(),
                        claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 关闭合单：直连停用前置。 */
    @PostMapping("/v1/admin/dm/combine/disable")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_COMBINE_DISABLE)
    public Result<DirectView> disableCombine(@RequestParam("tenant_id") String tenantId,
                                             @RequestParam("mch_no") String mchNo) {
        TokenClaims claims = requirePlatform();
        return Result.ok(service.disableCombine(tenantId, mchNo, claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * 注销前置检查。
     *
     * <p>本端点只做"平台可以代发注销申请"的前置校验，<b>不代替商户撤销渠道商户号</b>：
     * 渠道侧解约必须由商户自行办理并回传证明（§7.1.4）。真正的主体状态变更
     * 由作业单 {@code /v1/admin/dm/status} 完成。</p>
     */
    @PostMapping("/v1/admin/dm/close")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_CLOSE)
    public Result<DirectView> close(@RequestParam("tenant_id") String tenantId,
                                    @RequestParam("mch_no") String mchNo) {
        requirePlatform();
        DirectView view = service.detail(tenantId, mchNo);
        if (view.combinePayEnabled()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "停用/注销直连商户前必须关闭合单能力并处理在途合单");
        }
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/dm/page")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_PAGE)
    public Result<List<DirectView>> page(@RequestParam(name = "status", required = false) String status,
                                         @RequestParam(name = "keyword", required = false) String keyword,
                                         @RequestParam(name = "page", defaultValue = "1") int page,
                                         @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return Result.ok(service.list(status, keyword, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * ⑤ 账号初始化（§7.1.1）：建管理员 + 授 DIRECT_MERCHANT 数据域。
     *
     * <p>本域只负责校验直连主体存在并把主体置为 PROVISIONING；真正建管理员需要
     * 身份域契约（当前 IdentityApi 未暴露建号方法）。契约缺失时返回明确的未装配错误，
     * <b>不返回成功</b>——伪成功会让运营以为"无人可登录"已经解决。</p>
     */
    @PostMapping("/v1/admin/dm/init-admin")
    @RequirePermission(PermissionCodes.MERCHANT_DIRECT_UPDATE)
    public Result<Object> initAdmin(@RequestParam("tenant_id") String tenantId,
                                    @RequestParam("mch_no") String mchNo,
                                    @RequestParam(name = "login_name", required = false) String loginName) {
        TokenClaims claims = requirePlatform();
        // 先校验直连主体存在（非直连返回 404，不泄露服务商商户）。
        service.detail(tenantId, mchNo);
        com.pay.milipay.contracts.govern.ProvisionOwnerApi api = provisionOwnerApiProvider == null
                ? null : provisionOwnerApiProvider.getIfAvailable();
        if (api == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "身份域开通编排未装配，无法初始化直连管理员（需批次4接线 ProvisionOwnerApi）");
        }
        String status = api.ensureOwnerProvisioning("DIRECT", mchNo, tenantId);
        long admins = api.activeAdminCount(tenantId);
        if (admins <= 0) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "直连主体已置为 " + status + "，但身份域未提供管理员创建契约"
                            + "（login_name=" + loginName + "），需批次4接线；当前未创建任何账号");
        }
        api.markOwnerActive("DIRECT", mchNo, claims.accountId());
        return Result.ok(java.util.Map.of("mch_no", mchNo, "tenant_id", tenantId,
                        "owner_status", "ACTIVE", "admin_count", admins,
                        "data_scope", "DIRECT_MERCHANT"),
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
