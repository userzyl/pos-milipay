package com.pay.milipay.govern.controller.partner;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.controller.dto.PartnerTicketReplyRequest;
import com.pay.milipay.govern.controller.dto.TicketMessageVo;
import com.pay.milipay.govern.controller.dto.TicketVo;
import com.pay.milipay.govern.service.TicketAlertService;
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

/** 服务商端工单（P-SP-09）：只读写本租户工单。 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class PartnerTicketController {

    public record TicketCreateRequest(String ticketType, String priority, String subject) {
    }

    private final TicketAlertService ticketService;

    public PartnerTicketController(TicketAlertService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping("/v1/partner/tickets")
    @RequirePermission(PermissionCodes.SP_TICKET_READ)
    public Result<List<TicketVo>> tickets(@RequestParam(name = "status", required = false) String status) {
        TokenClaims claims = requirePartner();
        return Result.ok(TicketVo.ofList(ticketService.ticketsByTenant(claims.tenantId(), status)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/tickets/detail")
    @RequirePermission(PermissionCodes.SP_TICKET_DETAIL)
    public Result<TicketVo> ticket(@RequestParam("ticket_no") String ticketNo) {
        TokenClaims claims = requirePartner();
        return Result.ok(TicketVo.of(ticketService.ticket(claims.tenantId(), ticketNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/partner/tickets")
    @RequirePermission(PermissionCodes.SP_TICKET_CREATE)
    public Result<TicketVo> create(@RequestBody TicketCreateRequest request) {
        TokenClaims claims = requirePartner();
        if (request == null || request.ticketType() == null || request.subject() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(TicketVo.of(ticketService.createTicket(request.ticketType(), claims.tenantId(),
                        request.priority(), "PARTNER", request.subject())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/partner/tickets/reply")
    @RequirePermission(PermissionCodes.SP_TICKET_REPLY)
    public Result<TicketMessageVo> reply(@RequestBody PartnerTicketReplyRequest request) {
        TokenClaims claims = requirePartner();
        if (request == null || request.ticketNo() == null || request.ticketNo().isBlank()
                || request.content() == null || request.content().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(TicketMessageVo.of(ticketService.reply(claims.tenantId(),
                        request.ticketNo(), "PARTNER", claims.accountId(), request.content())),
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
