package com.pay.milipay.trade.service;

import com.pay.milipay.common.api.PageResult;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface TradeOrderService extends com.pay.milipay.contracts.trade.TradeQueryApi {

    /**
     * 下单命令。金额单位分。
     *
     * <p>§9 拆单/合单：{@code bizType} 取 PAY（默认）/ SPLIT（拆单）/ MERGE（合单），
     * {@code bizNo} 为业务组号——拆单时一个业务单对应多张支付单，合单时一次付款对应多商户。
     * 合单仅直连允许，且必须由调用方显式确认四前置已满足（{@code mergeCapabilityConfirmed}），
     * 平台不替调用方猜测能力是否开通。</p>
     */
    public record CreateCommand(String appId, String outTradeNo, String channelCode, String scene,
                                String subject, long amountFen, String notifyUrl,
                                String payMode, String openId, String authCode,
                                String clientIp, String openIdAppId,
                                String bizType, String bizNo, boolean mergeCapabilityConfirmed) {

        /** 兼容 12 参调用（S13 前）：无拆单/合单字段。 */
        public CreateCommand(String appId, String outTradeNo, String channelCode, String scene,
                             String subject, long amountFen, String notifyUrl,
                             String payMode, String openId, String authCode,
                             String clientIp, String openIdAppId) {
            this(appId, outTradeNo, channelCode, scene, subject, amountFen, notifyUrl,
                    payMode, openId, authCode, clientIp, openIdAppId, null, null, false);
        }

        /** 兼容 11 参调用（M03 前）：无 openid 所属 appid。 */
        public CreateCommand(String appId, String outTradeNo, String channelCode, String scene,
                             String subject, long amountFen, String notifyUrl,
                             String payMode, String openId, String authCode, String clientIp) {
            this(appId, outTradeNo, channelCode, scene, subject, amountFen, notifyUrl,
                    payMode, openId, authCode, clientIp, null);
        }

        /** 兼容旧调用：无小程序 openId 与被扫付款码。 */
        public CreateCommand(String appId, String outTradeNo, String channelCode, String scene,
                             String subject, long amountFen, String notifyUrl) {
            this(appId, outTradeNo, channelCode, scene, subject, amountFen, notifyUrl,
                    null, null, null, null, null);
        }

        /** 兼容 10 参调用：无客户端 IP。 */
        public CreateCommand(String appId, String outTradeNo, String channelCode, String scene,
                             String subject, long amountFen, String notifyUrl,
                             String payMode, String openId, String authCode) {
            this(appId, outTradeNo, channelCode, scene, subject, amountFen, notifyUrl,
                    payMode, openId, authCode, null);
        }
    }
    /** 对外订单快照；payParams 为渠道调起参数（主扫 code_url / 小程序预支付参数等）。
     *  S05：attemptNo 为第几次支付尝试；attemptCount 为同 (tenant, mch, out_trade_no) 下的
     *  支付单总数（列表/详情在查询时补充，渠道参数流转路径保持原值透传）。 */
    public record OrderView(String payNo, String outTradeNo, String mchNo, String appId, String scene,
                            long amount, long fee, Long paidAmount, String channelCode, String sourceNo,
                            String status, String channelStatus, LocalDateTime expireAt,
                            LocalDateTime paidAt, LocalDateTime createdAt,
                            java.util.Map<String, String> payParams, String channelOrderNo,
                            Integer attemptNo, Integer attemptCount) {

        public OrderView {
            payParams = payParams == null ? java.util.Map.of() : java.util.Map.copyOf(payParams);
        }

        /** 兼容既有 17 参调用（S05 归组展示前）。 */
        public OrderView(String payNo, String outTradeNo, String mchNo, String appId, String scene,
                         long amount, long fee, Long paidAmount, String channelCode, String sourceNo,
                         String status, String channelStatus, LocalDateTime expireAt,
                         LocalDateTime paidAt, LocalDateTime createdAt,
                         java.util.Map<String, String> payParams, String channelOrderNo) {
            this(payNo, outTradeNo, mchNo, appId, scene, amount, fee, paidAmount, channelCode,
                    sourceNo, status, channelStatus, expireAt, paidAt, createdAt, payParams,
                    channelOrderNo, null, null);
        }
    }
    public record QueryCommand(String tenantId, String payNo, String outTradeNo, String mchNo) {

        /** 兼容既有 3 参调用：无商户维度。 */
        public QueryCommand(String tenantId, String payNo, String outTradeNo) {
            this(tenantId, payNo, outTradeNo, null);
        }
    }
    public OrderView create(CreateCommand command);
    public java.util.Optional<com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot> find( String tenantId, String payNo);
    public java.util.Optional<com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot> findByPayNo( String payNo);
    public void markRefunded(String tenantId, String payNo, boolean full);
    public OrderView query(QueryCommand command);
    public PageResult<OrderView> page(String tenantId, String payNo, String outTradeNo, String mchNo, String status, int page, int pageSize);

    /**
     * S06：带渠道态筛选的交易列表。{@code channelStatus} 与 {@code status} 为 AND 组合
     * （如 {@code status='PAYING' AND channel_status='UNKNOWN'} 查"渠道未知"单），
     * 筛选口径同 §3.12.2。既有 {@link #page} 等价于 channelStatus 为空。
     */
    default PageResult<OrderView> pageOrders(String tenantId, String payNo, String outTradeNo,
                                             String mchNo, String status, String channelStatus,
                                             int page, int pageSize) {
        return page(tenantId, payNo, outTradeNo, mchNo, status, page, pageSize);
    }
    /** §9.9：交易记录管理面查询结果；total > 10000 时 cursorMode=true，翻页走时间+主键游标。 */
    public record SearchResult(List<OrderView> list, long total, boolean hasMore,
                               String nextCursor, boolean cursorMode) {
    }

    /** §9.9.3/§9.9.4：列表筛选 + 分页/游标/排序白名单。 */
    public SearchResult search(TradeSearchQuery query, int page, int pageSize);

    /**
     * §11.2 状态不符修正：只改支付单业务状态并追加一条状态轨迹（source=RECON），
     * 对账批次/明细/差异记录一律不动。
     */
    public OrderView correctStatus(String tenantId, String payNo, String targetStatus,
                                   String reasonCode, String evidenceRef, String operator);

    public List<java.util.Map<String, Object>> exportRows(String tenantId, String status, String mchNo, String payNo);
    public OrderView close(String tenantId, String payNo);
    /** 查单收敛：扫描超时 PAYING 订单并调用渠道查单；返回收敛笔数。 */
    public int queryPending(java.time.LocalDateTime cutoff);

    /** 扫超期未知态单（UNKNOWN）查渠道收敛，只对状态变化计数（T-18）。 */
    public int queryUnknown(java.time.LocalDateTime cutoff);

    /** 扫已过期未终态单，先查单后关单；返回成功关单笔数（T-19）。 */
    public int closeExpired(java.time.LocalDateTime cutoff);
}
