package com.pay.milipay.trade.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.trade.service.TradeRecordDetailService;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * §9.9.5 交易详情一屏：金额与快照、状态迁移时间线、回调记录、异常池处置、归属快照。
 *
 * <p>跨域关联（退款/分账/结算/分润）由各域管理面单独下钻：平台退款记录走
 * {@code /v1/admin/refunds}，分账/结算走 pay-settle 记录接口；本接口保证“任意单 →
 * 原支付”不丢筛选上下文（前端保留 tenant_id 与 pay_no）。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class TradeRecordDetailController {

    private final TradeRecordDetailService detailService;

    public TradeRecordDetailController(TradeRecordDetailService detailService) {
        this.detailService = detailService;
    }

    @GetMapping("/v1/admin/trade/records/detail")
    @RequirePermission(PermissionCodes.TRADE_ORDER_DETAIL)
    public Result<Map<String, Object>> detail(@RequestParam("tenant_id") String tenantId,
                                              @RequestParam("pay_no") String payNo) {
        requirePlatform();
        return Result.ok(detailService.detail(tenantId, payNo),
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
