package com.pay.milipay.common.toolkit;

/** 开放 API 过滤器写入请求属性的键，供接入层与辅助接口共用。 */
public final class OpenApiAttributes {
    public static final String APP_ID = "pay.openapp.appId";
    public static final String TENANT_ID = "pay.openapp.tenantId";
    public static final String KEY_ID = "pay.openapp.keyId";
    public static final String NONCE = "pay.openapp.nonce";

    private OpenApiAttributes() {
    }
}
