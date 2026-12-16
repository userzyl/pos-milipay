package com.pay.milipay.adapters.wxpay.v2;

import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.wxpay.ClientIpRules;
import com.pay.milipay.kernel.channel.ChannelState;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 微信付款码支付（V2 {@code /pay/micropay}，S13 / V201）。
 *
 * <p>付款码支付现行只有 V2 接口（W20）；请求为 XML、APIv2 密钥签名，不需要双向证书。
 * 交易成功判断条件为 {@code return_code}、{@code result_code} 均为 SUCCESS 且
 * {@code trade_type=MICROPAY}；{@code SYSTEMERROR}/{@code BANKERROR} 为支付结果未知，
 * {@code USERPAYING} 为支付中，均不得判失败。</p>
 */
public final class WxV2MicropayApi {

    /** 付款码同步扣款结果。金额为分；渠道未回传时为 null。 */
    public record Result(ChannelState state, String channelOrderNo, Long orderAmountFen,
                         Long payerAmountFen, String rawStatus) {
    }

    private final WxV2Client client;
    private final String apiPath;
    private final String appId;
    private final String mchId;
    private final String subAppId;
    private final String subMchId;
    private final boolean partner;

    public WxV2MicropayApi(WxV2Client client, String apiPath, String appId, String mchId,
                           String subAppId, String subMchId, boolean partner) {
        this.client = client;
        this.apiPath = apiPath == null || apiPath.isBlank() ? "/pay/micropay" : apiPath;
        this.appId = appId;
        this.mchId = mchId;
        this.subAppId = subAppId;
        this.subMchId = subMchId;
        this.partner = partner;
    }

    /**
     * 发起付款码扣款。
     *
     * @param command  下单命令（authCode 必填）
     * @param serverIp 调用微信 API 的服务器出口 IP（V201 {@code spbill_create_ip}）
     */
    public Result micropay(ChannelAdapter.PayCommand command, String serverIp) {
        if (command == null || command.authCode() == null || command.authCode().isBlank()) {
            throw new IllegalArgumentException("WXPAY: auth_code required for micropay");
        }
        if (!ClientIpRules.isAcceptable(serverIp)) {
            throw new IllegalArgumentException(
                    "WXPAY: spbill_create_ip invalid (" + ClientIpRules.reason(serverIp) + ")");
        }
        Map<String, String> params = new LinkedHashMap<>();
        if (partner) {
            params.put("appid", appId);
            params.put("mch_id", mchId);
            if (subAppId != null && !subAppId.isBlank()) {
                params.put("sub_appid", subAppId);
            }
            params.put("sub_mch_id", subMchId);
        } else {
            params.put("appid", appId);
            params.put("mch_id", mchId);
        }
        String body = command.subject() == null || command.subject().isBlank()
                ? "门店-分店-商品" : command.subject();
        params.put("body", body.length() > 127 ? body.substring(0, 127) : body);
        params.put("out_trade_no", command.payNo());
        params.put("total_fee", Long.toString(command.amountFen()));
        params.put("spbill_create_ip", serverIp);
        params.put("auth_code", command.authCode());
        params.put("fee_type", command.currency() == null ? "CNY" : command.currency());
        if (command.expireAt() != null) {
            params.put("time_expire", command.expireAt()
                    .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));
        }
        Map<String, String> response = client.post(apiPath, params, false);
        if (response.isEmpty() || !client.verify(response)) {
            // 通信失败或应答验签不通过：舍弃应答，按未知处理（红线 13）
            return new Result(ChannelState.UNKNOWN, null, null, null, "INVALID_RESPONSE");
        }
        return map(response);
    }

    private static Result map(Map<String, String> response) {
        String returnCode = response.getOrDefault("return_code", "");
        String resultCode = response.getOrDefault("result_code", "");
        String errCode = response.getOrDefault("err_code", "");
        String tradeType = response.getOrDefault("trade_type", "");
        if (!"SUCCESS".equalsIgnoreCase(returnCode)) {
            // 通信标识非交易标识：通信失败一律未知
            return new Result(ChannelState.UNKNOWN, null, null, null,
                    errCode.isBlank() ? "RETURN_FAIL" : errCode);
        }
        if ("SUCCESS".equalsIgnoreCase(resultCode)
                && "MICROPAY".equalsIgnoreCase(tradeType)) {
            return new Result(ChannelState.SUCCESS, response.get("transaction_id"),
                    parseLong(response.get("total_fee")), parseLong(response.get("cash_fee")),
                    "SUCCESS");
        }
        if ("USERPAYING".equalsIgnoreCase(errCode)) {
            return new Result(ChannelState.PROCESSING, null, null, null, errCode);
        }
        if ("SYSTEMERROR".equalsIgnoreCase(errCode) || "BANKERROR".equalsIgnoreCase(errCode)) {
            return new Result(ChannelState.UNKNOWN, null, null, null, errCode);
        }
        // §4.11.1：渠道返回"订单已存在/已支付"按成功处理并查单确认，不得直接判失败——
        // 付款码同步返回 ERROR 时用户可能已被扣款，判失败会释放冻结并造成漏记账。
        if ("ORDERPAID".equalsIgnoreCase(errCode) || "ORDEREXISTS".equalsIgnoreCase(errCode)) {
            return new Result(ChannelState.PROCESSING, null, null, null, errCode);
        }
        return new Result(ChannelState.FAILED, null, null, null,
                errCode.isBlank() ? resultCode : errCode);
    }

    private static Long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
