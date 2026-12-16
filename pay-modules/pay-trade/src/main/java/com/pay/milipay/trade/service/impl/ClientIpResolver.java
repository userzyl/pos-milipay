package com.pay.milipay.trade.service.impl;

import com.pay.milipay.adapters.wxpay.ClientIpRules;

/**
 * H5 客户端 IP 还原（§4.11.2 / 红线 13）。
 *
 * <p>只在 H5 场景调用。安全边界：
 * <ul>
 *   <li>只信任 Servlet 容器（Tomcat RemoteIpValve）按 {@code internal-proxies} 还原后的
 *       {@code request.getRemoteAddr()}，<b>不自己解析 X-Forwarded-For</b>——
 *       自解析等于允许任何客户端伪造首跳，绕过白名单限制；</li>
 *   <li>还原结果仍要过 {@link ClientIpRules}：回环 / 内网 / 链路本地一律拒绝；</li>
 *   <li>非 H5 场景返回 null，适配器不写 {@code scene_info}。</li>
 * </ul></p>
 */
final class ClientIpResolver {

    private ClientIpResolver() {
    }

    /**
     * 按场景决定是否携带客户端 IP。
     *
     * @param scene 业务场景
     * @param rawIp controller 从 {@code HttpServletRequest#getRemoteAddr()} 取的地址
     * @return H5 场景返回合法 IP；其它场景或非法 IP 返回 null
     */
    static String resolveForScene(String scene, String rawIp) {
        if (scene == null) {
            return null;
        }
        String normalized = scene.trim().toUpperCase(java.util.Locale.ROOT);
        boolean h5 = normalized.contains("H5") || normalized.contains("WAP");
        if (!h5) {
            return null;
        }
        return ClientIpRules.isAcceptable(rawIp) ? rawIp.trim() : null;
    }

    /** H5 场景是否拿到了可用 IP；用于下单前置给出明确错误，而不是等渠道拒单。 */
    static boolean h5RequiresClientIp(String scene) {
        if (scene == null) {
            return false;
        }
        String normalized = scene.trim().toUpperCase(java.util.Locale.ROOT);
        return normalized.contains("H5") || normalized.contains("WAP");
    }
}
