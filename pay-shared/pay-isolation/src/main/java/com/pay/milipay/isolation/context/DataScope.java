package com.pay.milipay.isolation.context;

/**
 * 数据域四值（02/06 §2）。只收窄不放宽，不得由请求参数指定。
 */
public enum DataScope {
    PLATFORM,
    SERVICE_PROVIDER,
    MERCHANT,
    DIRECT_MERCHANT
}
