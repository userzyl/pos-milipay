package com.pay.milipay.access.route;

/**
 * 接口族与签名要求（02/12 §11）。
 *
 * <p>族决定鉴权方式与限流档位；未登记前缀一律拒绝，避免内部信息通过 404 细节泄漏。
 * 后台族、身份族不走应用签名；交易/查询/扩展/辅助族走应用签名。</p>
 */
public final class PathFamily {

    /** 六族 + 未登记。辅助族在契约中称 ASSIST，表 T-98 字典写作 ASSIST。 */
    public enum Family {
        TRADE, QUERY, EXT, ASSIST, IDENTITY, BACKEND, UNREGISTERED
    }

    private PathFamily() {
    }

    /**
     * 分类路径（不含查询串）。
     *
     * @param path 请求路径
     * @return 族；未登记路径返回 UNREGISTERED
     */
    public static Family classify(String path) {
        if (path == null || path.isBlank()) {
            return Family.UNREGISTERED;
        }
        String p = path;
        if (p.startsWith("/v1/pay/") || p.startsWith("/v1/refund/") || p.startsWith("/v1/split/")) {
            return Family.TRADE;
        }
        if (p.startsWith("/v1/ext/")) {
            return Family.EXT;
        }
        if (p.startsWith("/v1/helper/")) {
            return Family.ASSIST;
        }
        if (p.startsWith("/v1/auth/") || p.startsWith("/v1/account/")) {
            return Family.IDENTITY;
        }
        if (p.startsWith("/v1/admin/") || p.startsWith("/v1/partner/")
                || p.startsWith("/v1/mch/") || p.startsWith("/v1/dm/")) {
            return Family.BACKEND;
        }
        // 查询族：/v1/{域}/query 或 /v1/{域}/list，域为单段
        if (p.startsWith("/v1/")) {
            String rest = p.substring("/v1/".length());
            String[] segments = rest.split("/");
            if (segments.length == 2 && ("query".equals(segments[1]) || "list".equals(segments[1]))) {
                return Family.QUERY;
            }
        }
        return Family.UNREGISTERED;
    }

    /**
     * 是否必须通过应用签名（开放 API）。
     */
    public static boolean requiresAppSignature(String path) {
        Family family = classify(path);
        return family == Family.TRADE || family == Family.QUERY
                || family == Family.EXT || family == Family.ASSIST;
    }

    /**
     * 是否免签入口。仅 GET /v1/helper/ping；POST ping 必须验签（02/12 §11）。
     */
    public static boolean isPublic(String method, String path) {
        if (path == null) {
            return false;
        }
        if ("GET".equalsIgnoreCase(method) && "/v1/helper/ping".equals(path)) {
            return true;
        }
        // 登录前匿名接口：login 与短信发送/登录
        return "/v1/auth/login".equals(path)
                || "/v1/auth/sms/send".equals(path)
                || "/v1/auth/sms/login".equals(path);
    }

    /**
     * helper 沙箱专属接口：生产环境必须返回明确“不支持”，不能隐藏成 404。
     */
    public static boolean sandboxOnlyHelper(String path) {
        return "/v1/helper/sign/verify".equals(path) || "/v1/helper/callback/test".equals(path);
    }
}
