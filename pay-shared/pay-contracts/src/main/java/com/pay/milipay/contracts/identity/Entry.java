package com.pay.milipay.contracts.identity;

/**
 * 登录入口（02/06 §2）。入口只描述"从哪端登录"，不是权限范围。
 */
public enum Entry {
    MGMT,
    PARTNER,
    MCH,
    DM,
    CASHIER
}
