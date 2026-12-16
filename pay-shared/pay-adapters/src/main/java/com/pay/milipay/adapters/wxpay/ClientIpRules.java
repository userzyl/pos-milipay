package com.pay.milipay.adapters.wxpay;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * H5 支付客户端 IP 判定（§4.11.2 / §4.11.7 红线 13）。
 *
 * <p>微信要求 {@code scene_info.payer_client_ip} 是**用户真实出口 IP**。
 * 线上最常见的三个错误是：填 {@code 127.0.0.1}、填内网段、填服务器自己的出口 IP。
 * 三者都会被渠道判为风险请求或直接拒单，因此在下单前置就拒绝，
 * 而不是等渠道返回"参数错误"污染成功率统计。</p>
 *
 * <p>本类只做**地址合法性**判定；可信首跳的还原由 trade 层
 * （{@code ClientIpResolver}）完成——适配器不解析 HTTP 头（§4.12.1 只做协议转换）。</p>
 */
public final class ClientIpRules {

    private ClientIpRules() {
    }

    /** 是否接受作为 payer_client_ip 的地址。 */
    public static boolean isAcceptable(String ip) {
        return reason(ip) == null;
    }

    /**
     * 判断不接受的原因；接受时返回 null。
     *
     * @param ip 待校验地址
     * @return {@code NULL} / {@code MALFORMED} / {@code LOOPBACK} / {@code PRIVATE} /
     *         {@code LINK_LOCAL} / {@code UNSPECIFIED} 之一
     */
    public static String reason(String ip) {
        if (ip == null || ip.isBlank()) {
            return "NULL";
        }
        String value = ip.trim();
        // 带端口或 XFF 逗号串一律视为调用方没做还原，拒绝比猜测安全
        if (value.indexOf(',') >= 0 || value.contains(":")) {
            return "MALFORMED";
        }
        InetAddress address;
        try {
            address = InetAddress.getByName(value);
        } catch (UnknownHostException e) {
            return "MALFORMED";
        }
        if (address.isAnyLocalAddress()) {
            return "UNSPECIFIED";
        }
        if (address.isLoopbackAddress()) {
            return "LOOPBACK";
        }
        if (address.isLinkLocalAddress()) {
            return "LINK_LOCAL";
        }
        if (address.isSiteLocalAddress()) {
            return "PRIVATE";
        }
        // 100.64/10 运营商级 NAT、169.254 元数据服务等已在上面覆盖；
        // IPv6 ULA (fc00::/7) 不被 isSiteLocalAddress 全量覆盖，单独判。
        byte[] raw = address.getAddress();
        if (raw.length == 16 && (raw[0] & 0xFE) == 0xFC) {
            return "PRIVATE";
        }
        return null;
    }

    /** 是否为私网/回环等"不能出现在公网请求里"的地址。 */
    public static boolean isInternal(String ip) {
        String reason = reason(ip);
        return "LOOPBACK".equals(reason) || "PRIVATE".equals(reason)
                || "LINK_LOCAL".equals(reason) || "UNSPECIFIED".equals(reason);
    }
}
