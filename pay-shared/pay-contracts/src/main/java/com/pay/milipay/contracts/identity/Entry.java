package com.pay.milipay.contracts.identity;

/**
 * 登录入口（02/06 §2）。入口只描述"从哪端登录"，不是权限范围。
 */
public enum Entry {
    MGMT,
    PARTNER,
    MCH,
    DM,
    CASHIER;

    /**
     * 入口会话 Cookie 名（F15 G3）：{@code POS_<ENTRY>_SID}。
     * 登录按 entry 下发，网关按请求路径族选同名 Cookie，禁止跨族回退。
     */
    public String cookieName() {
        return "POS_" + name() + "_SID";
    }
}
