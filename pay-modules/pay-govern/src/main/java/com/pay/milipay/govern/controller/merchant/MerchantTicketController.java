package com.pay.milipay.govern.controller.merchant;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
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

/** 商户端工单（P-MC-11）：tenant 只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class MerchantTicketController {

    public record TicketCreateRequest(String ticketType, String priority, String subject) {
    }

    public record TicketReplyRequest(String ticketNo, String content) {
    }

    private final TicketAlertService ticketService;

    public MerchantTicketController(TicketAlertService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping("/v1/mch/tickets")
    @RequirePermission(PermissionCodes.MCH_TICKET_READ)
    public Result<List<TicketVo>> tickets(@RequestParam(name = "status", required = false) String status) {
        TokenClaims claims = requireMerchant();
        return Result.ok(TicketVo.ofList(ticketService.ticketsByTenant(claims.tenantId(), status)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/tickets/detail")
    @RequirePermission(PermissionCodes.MCH_TICKET_DETAIL)
    public Result<TicketVo> ticket(@RequestParam("ticket_no") String ticketNo) {
        TokenClaims claims = requireMerchant();
        return Result.ok(TicketVo.of(ticketService.ticket(claims.tenantId(), ticketNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/tickets")
    @RequirePermission(PermissionCodes.MCH_TICKET_CREATE)
    public Result<TicketVo> create(@RequestBody TicketCreateRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.ticketType() == null || request.subject() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(TicketVo.of(ticketService.createTicket(request.ticketType(),
                        claims.tenantId(), request.priority(), "MERCHANT", request.subject())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/tickets/reply")
    @RequirePermission(PermissionCodes.MCH_TICKET_REPLY)
    public Result<TicketMessageVo> reply(@RequestBody TicketReplyRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.ticketNo() == null || request.content() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(TicketMessageVo.of(ticketService.reply(claims.tenantId(),
                        request.ticketNo(), "MERCHANT", claims.accountId(), request.content())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requireMerchant() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.MERCHANT
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
