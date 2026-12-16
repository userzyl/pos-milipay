package com.pay.milipay.adapters.spi;

import com.pay.milipay.kernel.channel.ChannelState;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

/**
 * 渠道适配器 SPI。无状态，不持有租户/号源上下文，全部经 Request 传入。
 *
 * <p>TRD-08：下单结果除状态外还要带渠道单号与调起参数（二维码/预支付参数），
 * 场景（主扫/被扫/小程序/H5/APP）由 {@link PayCommand#scene()} 与 {@link PayCommand#payMode()} 决定。
 * 接口地址由 channel_api_config 注入，适配器内不得硬编码。</p>
 */
public interface ChannelAdapter {

    String channelCode();

    /**
     * 适配器是否具备发起真实请求的条件。simulation 模式恒为 true；
     * sandbox/prod 缺证书、密钥、商户号或场景接口配置时为 false，trade 在落单前拒绝。
     */
    default boolean ready() {
        return true;
    }

    /** 只读连通性探测（不产生资金动作）。返回可对外展示的状态摘要，不含密钥。 */
    default String probe() {
        return "NOT_SUPPORTED";
    }

    Set<String> capabilities();

    /** 仅状态的下单入口；支持调起参数的适配器应同时覆盖 {@link #payWithResult}。 */
    ChannelState pay(PayCommand command);

    /**
     * 带调起参数的下单结果。payParams 直接返回给商户/收银台：
     * 主扫 code_url、小程序 prepay 参数、H5 h5_url、APP prepay 参数。
     */
    default PayResult payWithResult(PayCommand command) {
        return PayResult.of(pay(command));
    }

    record PayResult(ChannelState state, Map<String, String> payParams, String channelOrderNo,
                     Long paidAmountFen, Long orderAmountFen) {

        public PayResult {
            payParams = payParams == null ? Map.of() : Map.copyOf(payParams);
        }

        /** 兼容四参构造：渠道未回传订单金额。 */
        public PayResult(ChannelState state, Map<String, String> payParams, String channelOrderNo,
                         Long paidAmountFen) {
            this(state, payParams, channelOrderNo, paidAmountFen, null);
        }

        /** 兼容既有三参构造：渠道未回传实付金额。 */
        public PayResult(ChannelState state, Map<String, String> payParams, String channelOrderNo) {
            this(state, payParams, channelOrderNo, null, null);
        }

        public static PayResult of(ChannelState state) {
            return new PayResult(state, Map.of(), null, null, null);
        }
    }

    ChannelState query(QueryCommand command);

    /**
     * 查单结果（F03）：除状态外带回渠道金额，供调用方做金额一致性校验。
     *
     * @param orderAmountFen 渠道回传的订单金额（分）；未回传为 null
     * @param payerAmountFen 渠道回传的实付金额（分，已扣优惠）；未回传为 null
     * @param rawStatus      渠道原始状态文本
     */
    record QueryResult(ChannelState state, Long orderAmountFen, Long payerAmountFen,
                       String channelOrderNo, String rawStatus) {
    }

    /**
     * 带金额的查单。默认委托 {@link #query}，金额为空；实现方应尽量回传金额（F03）。
     */
    default QueryResult queryWithResult(QueryCommand command) {
        return new QueryResult(query(command), null, null, null, null);
    }

    /** 是否仿真模式：仿真不触达渠道，允许金额缺失（F03）。 */
    default boolean simulationMode() {
        return false;
    }

    ChannelState refund(RefundCommand command);

    ChannelState close(CloseCommand command);

    /**
     * 撤销（支付撤销 ≠ 关单，§4.12.1 SPI 契约）。
     *
     * <p>已付款但当笔可撤销时走本方法；不支持撤销的渠道返回 {@link ChannelState#UNKNOWN}
     * 由调用方回退到 {@link #close(CloseCommand)}，不得直接判成功。</p>
     */
    default ChannelState reverse(ReverseCommand command) {
        return ChannelState.UNKNOWN;
    }

    /**
     * 渠道对账单获取（§4.12.1）。
     *
     * <p>未实现必须抛 {@link AdapterNotReadyException}，不得返回空文件冒充"已对平"。</p>
     */
    default BillResult bill(BillCommand command) {
        throw new AdapterNotReadyException(channelCode() + ": bill not implemented");
    }

    /**
     * 回调验签（同步与异步共用）。未实现返回 false，调用方必须拒绝。
     *
     * @param headers  原始请求头（大小写不敏感取值）
     * @param rawBody  原始报文，不做任何解码或重组
     * @return 验签通过后的业务事件；验签失败抛 {@link NotifyVerificationException}
     */
    default NotifyEvent verifyNotify(Map<String, String> headers, String rawBody) {
        throw new NotifyVerificationException(channelCode() + ": verifyNotify not implemented");
    }

    /**
     * 下单命令。
     *
     * @param scene   业务场景：NATIVE(主扫) / MICROPAY(被扫) / JSAPI(小程序/公众号) / H5 / APP
     * @param sourceId 号源标识（对应文档 source_no）；凭证按它装配，禁止传 null
     * @param payMode 渠道内细分模式（如 MINI_PROGRAM），可为空
     * @param openId  小程序/公众号支付必填
     * @param authCode 被扫付款码，MICROPAY 必填
     * @param expireAt 渠道侧过期时间，可空
     * @param clientIp 客户端 IP（H5 场景必填，由可信首跳恢复，禁回环/内网）
     * @param appAuthToken 支付宝 ISV 授权令牌，非授权模式为空
     * @param openIdAppId  M03：付款人 openid 所属微信 AppID（可空；用于校验 appid/openid 配套）
     */
    record PayCommand(String tenantId, String payNo, long amountFen, String currency,
                      String scene, String sourceId, String notifyUrl, String appId,
                      String subject, String payMode, String openId, String authCode,
                      LocalDateTime expireAt, String clientIp, String appAuthToken,
                      String openIdAppId) {

        /** 兼容旧调用：无场景细参、openId、付款码与过期时间。 */
        public PayCommand(String tenantId, String payNo, long amountFen, String currency,
                          String scene, String sourceId, String notifyUrl) {
            this(tenantId, payNo, amountFen, currency, scene, sourceId, notifyUrl,
                    null, null, null, null, null, null, null, null, null);
        }

        /** 兼容 13 参调用：无客户端 IP、授权令牌与 openid 所属 appid。 */
        public PayCommand(String tenantId, String payNo, long amountFen, String currency,
                          String scene, String sourceId, String notifyUrl, String appId,
                          String subject, String payMode, String openId, String authCode,
                          LocalDateTime expireAt) {
            this(tenantId, payNo, amountFen, currency, scene, sourceId, notifyUrl, appId,
                    subject, payMode, openId, authCode, expireAt, null, null, null);
        }

        /** 兼容 15 参调用（M03 前）。 */
        public PayCommand(String tenantId, String payNo, long amountFen, String currency,
                          String scene, String sourceId, String notifyUrl, String appId,
                          String subject, String payMode, String openId, String authCode,
                          LocalDateTime expireAt, String clientIp, String appAuthToken) {
            this(tenantId, payNo, amountFen, currency, scene, sourceId, notifyUrl, appId,
                    subject, payMode, openId, authCode, expireAt, clientIp, appAuthToken, null);
        }
    }

    record QueryCommand(String tenantId, String payNo, String channelOrderNo, long amountFen) {
    }

    /** 退款单查询。与支付查单分开：不得用支付结果推断退款结果（TX-11 / P1-8）。 */
    record RefundQueryCommand(String tenantId, String refundNo, String payNo, long amountFen) {
    }

    /**
     * 退款结果查询。未实现/渠道不支持必须返回 UNKNOWN，调用方保持冻结并转人工；
     * 禁止回退到 {@link #query(QueryCommand)}（那是支付状态）。
     */
    default ChannelState refundQuery(RefundQueryCommand command) {
        return ChannelState.UNKNOWN;
    }

    /**
     * 退款命令。
     *
     * <p>渠道字段约束（M05）：
     * <ul>
     *   <li>微信 {@code out_refund_no}：只允许数字、大小写字母和 {@code _-|*@}，长度 ≤64；
     *       同一退款单号多次请求只退一笔，重试必须沿用原单号（W09）。</li>
     *   <li>微信 {@code reason}：UTF-8 编码后不超过 80 字节（W09）。</li>
     *   <li>支付宝 {@code out_request_no}：部分退款必传，重试不得变更，否则可能重复退款（A12）。</li>
     * </ul>
     * </p>
     */
    record RefundCommand(String tenantId, String refundNo, String payNo,
                         long refundAmountFen, long totalAmountFen, String reason,
                         String channelOrderNo) {

        /** 兼容构造器：未提供渠道单号时按商户单号退款（微信/支付宝均接受）。 */
        public RefundCommand(String tenantId, String refundNo, String payNo,
                             long refundAmountFen, long totalAmountFen, String reason) {
            this(tenantId, refundNo, payNo, refundAmountFen, totalAmountFen, reason, null);
        }
    }

    record CloseCommand(String tenantId, String payNo, String channelOrderNo) {
    }

    /** 撤销命令：与关单区分，跨日或不支持撤销时由调用方回退关单。 */
    record ReverseCommand(String tenantId, String payNo, String channelOrderNo, long amountFen,
                          String reason) {
    }

    /** 对账单拉取命令。账单日以渠道时区为准，类型由渠道定义（ALL/SUCCESS/REFUND 等）。 */
    record BillCommand(String tenantId, String sourceNo, java.time.LocalDate billDate,
                       String billType) {
    }

    /** 对账单结果：文件名 + 原始内容。解析由调用方完成，适配器只做协议转换。 */
    record BillResult(String fileName, byte[] content) {

        public BillResult {
            content = content == null ? new byte[0] : content.clone();
        }

        @Override
        public byte[] content() {
            return content.clone();
        }
    }

    /** 验签后的回调事件。rawPayload 为解密/去壳后的业务报文，字段由渠道定义。 */
    record NotifyEvent(String channelCode, String eventType, Map<String, String> attributes,
                       String rawPayload) {

        public NotifyEvent {
            attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
        }
    }

    record SplitCommand(String tenantId, String splitNo, String payNo, String receiverNo,
                        long amountFen) {
    }

    /**
     * 表单式异步通知验签（M04）：验签失败必须抛 {@link NotifyVerificationException}，
     * 不得返回未验签的事件。未实现的渠道保持默认抛错（回调入口按 401 处理）。
     */
    default NotifyEvent verifyNotifyForm(Map<String, String> form) {
        throw new NotifyVerificationException("notify form not supported by " + channelCode());
    }

    /** 渠道分账；未实现的适配器返回 UNKNOWN，不判成功。 */
    default ChannelState split(SplitCommand command) {
        return ChannelState.UNKNOWN;
    }

    /** 渠道分账回退；未实现返回 UNKNOWN，不判成功。 */
    default ChannelState splitReverse(SplitCommand command) {
        return ChannelState.UNKNOWN;
    }

    /**
     * 分账结果查询（S11 / W17：查询分账单 {@code out_order_no}）。未实现返回 UNKNOWN。
     * 查询是 GET 读操作，实现方应接 {@link NetworkRetry}。
     */
    default ChannelState splitQuery(SplitCommand command) {
        return ChannelState.UNKNOWN;
    }

    /**
     * 分账回退结果查询（S11 / W17：{@code GET return-orders/{out_return_no}}）。
     * 未实现返回 UNKNOWN——F02 / 裁决 2：回退未知不退本金，不新增状态值，
     * 调用方保持 reverse_pending 转人工。
     */
    default ChannelState splitReverseQuery(SplitCommand command) {
        return ChannelState.UNKNOWN;
    }

    /**
     * 添加分账接收方（S11 / W17：{@code receivers/add}）。带副作用（建立分账关系），
     * 未实现的渠道必须抛 {@link AdapterNotReadyException}，不得返回"已添加"。
     */
    default ChannelState addSplitReceiver(SplitCommand command) {
        throw new AdapterNotReadyException(
                channelCode() + ": addSplitReceiver not implemented");
    }

    /**
     * P-D3：进件提交。未实现的渠道必须抛 {@link AdapterNotReadyException}，
     * 不得返回"已开通"或伪造回执（红线 9）。
     */
    default ApplymentResult submitApplyment(ApplymentCommand command) {
        throw new AdapterNotReadyException(channelCode() + ": submitApplyment not implemented");
    }

    /** P-D3：进件媒体上传，返回渠道 media_id；未实现必须抛未就绪。 */
    default String uploadApplymentMedia(byte[] file, String filename) {
        throw new AdapterNotReadyException(channelCode() + ": uploadApplymentMedia not implemented");
    }

    /** P-D3：进件状态查询（按渠道申请单号或业务编号二选一）。 */
    default ApplymentResult queryApplyment(ApplymentQueryCommand command) {
        throw new AdapterNotReadyException(channelCode() + ": queryApplyment not implemented");
    }

    /**
     * 进件提交命令（渠道语义，不含平台商户模型）。
     *
     * @param businessCode    业务申请编号（微信 business_code；同一编号重提覆盖原单）
     * @param fields          明文普通字段：JSON 顶层键值，值为 {@code Map<String,Object>}
     *                        时表示嵌套资料组（P1-9 / W18：如 bank_account_info）
     * @param sensitiveFields 需要渠道公钥加密的字段（如证件号、银行卡号）；
     *                        键支持 "{组.字段}" 点路径，加密后写回嵌套组
     */
    record ApplymentCommand(String tenantId, String sourceNo, String channelCode,
                            String businessCode, Map<String, Object> fields,
                            Map<String, String> sensitiveFields) {
    }

    /** 进件查询命令：applymentId 优先，为空时按 businessCode 查。 */
    record ApplymentQueryCommand(String tenantId, String sourceNo, String channelCode,
                                 String businessCode, String applymentId) {
    }

    /**
     * 进件回执结果。finished 仅在渠道明确"完成且拿到子商户号"时为 true，
     * 调用方不得用 step/status 自行推断开通。
     */
    record ApplymentResult(String businessCode, String applymentId, String subMchid,
                           String signUrl, String rawState, String stateMsg,
                           String auditDetailJson, boolean finished) {
    }
}
