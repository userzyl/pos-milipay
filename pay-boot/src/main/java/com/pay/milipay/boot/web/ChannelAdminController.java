package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.channel.service.ChannelAdminService;
import com.pay.milipay.channel.service.ChannelAdminService.ChannelView;
import com.pay.milipay.channel.service.ChannelAdminService.SourceView;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 渠道/号源管理端接口（P2-02 核心切片）。只允许平台域访问；
 * 号源状态写操作由 ChannelAdminService 做状态机与四要素校验。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelAdminController {

    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");

    public record SourceStatusRequest(String sourceNo, String status) {
    }

    private final ChannelAdminService service;

    public ChannelAdminController(ChannelAdminService service) {
        this.service = service;
    }

    @GetMapping("/v1/admin/channel/list")
    public Result<List<ChannelView>> channels() {
        requirePlatform();
        return Result.ok(service.channels(), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/source/list")
    public Result<List<SourceView>> sources(@RequestParam(name = "channel_code", required = false) String channelCode) {
        requirePlatform();
        return Result.ok(service.sources(channelCode), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/source/status")
    public Result<SourceView> changeStatus(@RequestBody SourceStatusRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.sourceNo() == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SourceView view = service.changeStatus(request.sourceNo(), request.status());
        AUDIT.info("action=SOURCE_STATUS_CHANGE actor={} source={} status={}",
                claims.accountId(), request.sourceNo(), request.status());
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
