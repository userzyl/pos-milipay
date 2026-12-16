package com.pay.milipay.trade.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * §9.9.3/§9.9.4 交易记录查询条件（仅平台侧使用）。
 *
 * <p>字段全部是显式白名单，SQL 只允许通过 {@code PayOrderMapper.search} 拼装；
 * 时间列、排序字段由服务层先归一化到固定枚举值，再交给 XML 的 choose 分支。</p>
 */
public class TradeSearchQuery {

    public String tenantId;
    /** 服务商号：经 order_attribution_snapshot.biz_owner 过滤（主体三级级联第一级）。 */
    public String spNo;
    public String mchNo;
    public String appId;
    public List<String> channelCodes;
    /** 号源精确（仅平台侧可见）。 */
    public String sourceNo;
    public String scene;
    public List<String> statuses;
    public String channelStatus;
    public Long amountMin;
    public Long amountMax;
    public String payNo;
    public String outTradeNo;
    public String channelOrderNo;
    public String refundNo;
    /** 单号族任一精确匹配（pay_no/out_trade_no/渠道单号/refund_no）。 */
    public String anyNo;
    /** 单号族后 6 位模糊。 */
    public String noSuffix;
    /** 付款人标识后四位（phone/card tail，来源 extra_json.payer_tail）。 */
    public String payerTail;
    public Boolean hasRefund;
    public Boolean hasSplit;
    public Boolean hasDispute;
    public Boolean inAbnormalPool;
    /** 重试次数 > N（同 out_trade_no 下 attempt_no > N）。 */
    public Integer retryOver;
    /** TRADE=交易时间(created_at) / COMPLETE=完成时间(paid_at)。 */
    public String timeField;
    public LocalDateTime from;
    public LocalDateTime to;
    /** TRADE_TIME / AMOUNT / STATUS。 */
    public String orderBy;
    public boolean asc;
    public boolean cursorMode;
    public LocalDateTime cursorTime;
    public Long cursorId;
    public int limit;
}
