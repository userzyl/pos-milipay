package com.pay.milipay.govern.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.controller.dto.AnnouncementVo;
import com.pay.milipay.govern.service.AnnouncementService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台公告管理（GV-31 / P-OP-11 平台治理）。
 *
 * <p>只允许平台数据域；操作人取令牌。发布/下线由服务层写 op_log 留痕。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class AnnouncementAdminController {

    public record AnnouncementSaveRequest(
            @JsonProperty("ann_no") String annNo,
            @JsonProperty("scope") String scope,
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("title") String title,
            @JsonProperty("content_ref") String contentRef,
            @JsonProperty("publish_at") LocalDateTime publishAt,
            @JsonProperty("expire_at") LocalDateTime expireAt) {
    }

    public record AnnouncementPublishRequest(
            @JsonProperty("ann_no") String annNo,
            @JsonProperty("publish_at") LocalDateTime publishAt) {
    }

    public record AnnouncementActionRequest(@JsonProperty("ann_no") String annNo) {
    }

    private final AnnouncementService announcementService;

    public AnnouncementAdminController(AnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    @GetMapping("/v1/admin/govern/announcements")
    @RequirePermission(PermissionCodes.GOV_ANNOUNCEMENT_PAGE)
    public Result<PageResult<AnnouncementVo>> page(
            @RequestParam(name = "scope", required = false) String scope,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return ok(AnnouncementVo.ofPage(announcementService.page(scope, status, tenantId, keyword,
                page, pageSize)));
    }

    @GetMapping("/v1/admin/govern/announcements/detail")
    @RequirePermission(PermissionCodes.GOV_ANNOUNCEMENT_DETAIL)
    public Result<AnnouncementVo> detail(@RequestParam("ann_no") String annNo) {
        requirePlatform();
        return ok(AnnouncementVo.of(announcementService.detail(annNo)));
    }

    @PostMapping("/v1/admin/govern/announcements")
    @RequirePermission(PermissionCodes.GOV_ANNOUNCEMENT_WRITE)
    public Result<AnnouncementVo> save(@RequestBody AnnouncementSaveRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(AnnouncementVo.of(announcementService.save(
                new AnnouncementService.AnnouncementCommand(request.annNo(), request.scope(),
                        request.tenantId(), request.title(), request.contentRef(),
                        request.publishAt(), request.expireAt(), claims.accountId()))));
    }

    @PostMapping("/v1/admin/govern/announcements/publish")
    @RequirePermission(PermissionCodes.GOV_ANNOUNCEMENT_PUBLISH)
    public Result<AnnouncementVo> publish(@RequestBody AnnouncementPublishRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.annNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(AnnouncementVo.of(announcementService.publish(request.annNo(),
                request.publishAt(), claims.accountId())));
    }

    @PostMapping("/v1/admin/govern/announcements/offline")
    @RequirePermission(PermissionCodes.GOV_ANNOUNCEMENT_OFFLINE)
    public Result<AnnouncementVo> offline(@RequestBody AnnouncementActionRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.annNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(AnnouncementVo.of(announcementService.offline(request.annNo(),
                claims.accountId())));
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
