package com.pay.milipay.contracts.identity;

/**
 * 账号密码登录阶段。tenant_id 不接受客户端传（由服务端解析，02/05 定稿）。
 *
 * <p>F12：新增 mfaCode（平台岗动态口令）；保留 4 参兼容构造，旧客户端不受影响。</p>
 */
public record LoginRequest(String tenantCode, String account, String password, Entry entry,
                           String mfaCode) {

    public LoginRequest(String tenantCode, String account, String password, Entry entry) {
        this(tenantCode, account, password, entry, null);
    }
}
