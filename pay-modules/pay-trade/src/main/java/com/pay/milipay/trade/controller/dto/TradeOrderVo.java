package com.pay.milipay.trade.controller.dto;

import com.pay.milipay.trade.service.TradeOrderService;
import java.time.LocalDateTime;

/** 交易单响应 VO（P-MC-02/P-OP-06）。 */
public class TradeOrderVo {
    public String payNo;
    public String outTradeNo;
    public String mchNo;
    public String appId;
    public String scene;
    public Long amount;
    public Long fee;
    public Long paidAmount;
    public String channelCode;
    public String sourceNo;
    public String status;
    public String channelStatus;
    /** S10：展示用（不进入导出/对账/开放 API）。 */
    @com.fasterxml.jackson.annotation.JsonProperty("status_display")
    public String statusDisplay;
    @com.fasterxml.jackson.annotation.JsonProperty("status_display_group")
    public String statusDisplayGroup;
    public LocalDateTime expireAt;
    /** 支付成功时刻；未支付为空。 */
    public LocalDateTime paidAt;
    /** 订单创建时刻。 */
    public LocalDateTime createdAt;
    /** S05：第几次支付尝试（失败/关闭后同单号重付递增）。 */
    @com.fasterxml.jackson.annotation.JsonProperty("attempt_no")
    public Integer attemptNo;
    /** S05：同 (tenant, mch, out_trade_no) 下支付单总数；查询时补充。 */
    @com.fasterxml.jackson.annotation.JsonProperty("attempt_count")
    public Integer attemptCount;

    public static TradeOrderVo of(TradeOrderService.OrderView src) {
        if (src == null) return null;
        TradeOrderVo vo = new TradeOrderVo();
        vo.payNo = src.payNo();
        vo.outTradeNo = src.outTradeNo();
        vo.mchNo = src.mchNo();
        vo.appId = src.appId();
        vo.scene = src.scene();
        vo.amount = src.amount();
        vo.fee = src.fee();
        vo.paidAmount = src.paidAmount();
        vo.channelCode = src.channelCode();
        vo.sourceNo = src.sourceNo();
        vo.status = src.status();
        vo.channelStatus = src.channelStatus();
        com.pay.milipay.contracts.dict.BillStatusDisplay.Display display =
                com.pay.milipay.contracts.dict.BillStatusDisplay.payment(src.status(),
                        src.channelStatus());
        vo.statusDisplay = display.label();
        vo.statusDisplayGroup = display.group();
        vo.expireAt = src.expireAt();
        vo.paidAt = src.paidAt();
        vo.createdAt = src.createdAt();
        vo.attemptNo = src.attemptNo();
        vo.attemptCount = src.attemptCount();
        return vo;
    }

    /** S10：管理端列表整页转换（保留 total/hasMore）。 */
    public static com.pay.milipay.common.api.PageResult<TradeOrderVo> ofPage(
            com.pay.milipay.common.api.PageResult<TradeOrderService.OrderView> src) {
        if (src == null) return null;
        return com.pay.milipay.common.api.PageResult.of(
                src.list().stream().map(TradeOrderVo::of).toList(), src.total(), src.hasMore());
    }
}
