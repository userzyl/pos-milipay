package com.pay.milipay.govern.controller.partner;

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
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 服务商端已发布公告（01/08 服务商端“公告与工单”）；tenant 只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class PartnerAnnouncementController {

    private final AnnouncementService announcementService;

    public PartnerAnnouncementController(AnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    @GetMapping("/v1/partner/announcements")
    @RequirePermission(PermissionCodes.SP_ANNOUNCEMENT_READ)
    public Result<List<AnnouncementVo>> announcements() {
        TokenClaims claims = requirePartner();
        return Result.ok(AnnouncementVo.publicList(
                        announcementService.visible("SP", claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePartner() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
