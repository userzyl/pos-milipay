package com.pay.milipay.adapters.wxpay.v2;

import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 微信付款码撤销（V2 {@code /secapi/pay/reverse}，S13 / V202）。
 *
 * <p>撤销 ≠ 退款：只用于"查单没有明确的支付结果"的场景，7 天内有效；已支付订单要退钱
 * 必须走申请退款（V3）。撤销请求需要双向证书；{@code recall=Y} 表示需要继续调用，
 * 本实现按官方建议最多重调 3 次。{@code USERPAYING}（用户正在支付中）与
 * {@code REVERSE_EXPIRE}（超过 7 天）不可重试。</p>
 */
public final class WxV2ReverseApi {

    /** 撤销结果；needRecall 为 true 表示 recall=Y 且已达到重调上限。 */
    public record Result(ChannelState state, boolean needRecall, String rawStatus) {
    }

    private static final int MAX_RECALL = 3;
    private static final long MIN_SECONDS_AFTER_PAY = 15L;

    private final WxV2Client client;
    private final String apiPath;
    private final String appId;
    private final String mchId;
    private final String subAppId;
    private final String subMchId;
    private final boolean partner;

    public WxV2ReverseApi(WxV2Client client, String apiPath, String appId, String mchId,
                          String subAppId, String subMchId, boolean partner) {
        this.client = client;
        this.apiPath = apiPath == null || apiPath.isBlank()
                ? "/secapi/pay/reverse" : apiPath;
        this.appId = appId;
        this.mchId = mchId;
        this.subAppId = subAppId;
        this.subMchId = subMchId;
        this.partner = partner;
    }

    /**
     * 发起撤销。
     *
     * @param command 撤销命令（transaction_id 优先于 out_trade_no）
     * @param paidAt  下单/扣款时刻；非空时校验"支付后至少 15 秒"（V202）
     */
    public Result reverse(ChannelAdapter.ReverseCommand command, LocalDateTime paidAt) {
        if (paidAt != null
                && Duration.between(paidAt, LocalDateTime.now()).getSeconds() < MIN_SECONDS_AFTER_PAY) {
            return new Result(ChannelState.FAILED, false, "LOCAL_GATE_15S");
        }
        Map<String, String> base = new LinkedHashMap<>();
        if (partner) {
            base.put("appid", appId);
            base.put("mch_id", mchId);
            if (subAppId != null && !subAppId.isBlank()) {
                base.put("sub_appid", subAppId);
            }
            base.put("sub_mch_id", subMchId);
        } else {
            base.put("appid", appId);
            base.put("mch_id", mchId);
        }
        if (command.channelOrderNo() != null && !command.channelOrderNo().isBlank()) {
            base.put("transaction_id", command.channelOrderNo());
        } else {
            base.put("out_trade_no", command.payNo());
        }
        String rawStatus = "";
        for (int attempt = 1; attempt <= MAX_RECALL; attempt++) {
            Map<String, String> response = client.post(apiPath, base, true);
            if (response.isEmpty() || !client.verify(response)) {
                return new Result(ChannelState.UNKNOWN, false, "INVALID_RESPONSE");
            }
            String returnCode = response.getOrDefault("return_code", "");
            String resultCode = response.getOrDefault("result_code", "");
            String errCode = response.getOrDefault("err_code", "");
            rawStatus = errCode.isBlank() ? resultCode : errCode;
            if (!"SUCCESS".equalsIgnoreCase(returnCode)) {
                return new Result(ChannelState.UNKNOWN, false,
                        errCode.isBlank() ? "RETURN_FAIL" : errCode);
            }
            if (!"SUCCESS".equalsIgnoreCase(resultCode)) {
                if ("USERPAYING".equalsIgnoreCase(errCode)
                        || "REVERSE_EXPIRE".equalsIgnoreCase(errCode)) {
                    // 支付中不允许撤销；超过 7 天不可撤销：均不可重试
                    return new Result(ChannelState.FAILED, false, errCode);
                }
                return new Result(ChannelState.UNKNOWN, false, rawStatus);
            }
            boolean recall = "Y".equalsIgnoreCase(response.getOrDefault("recall", "N"));
            if (!recall) {
                return new Result(ChannelState.SUCCESS, false, "SUCCESS");
            }
            // recall=Y：继续调用撤销，达到上限后交人工
        }
        return new Result(ChannelState.FAILED, true, "RECALL_EXHAUSTED");
    }
}
