package com.pay.milipay.contracts.identity;

/**
 * 账号密码登录入参。tenant_id 不来自客户端，由服务端解析（02/05 律五）。
 */
public record LoginRequest(String tenantCode, String account, String password, Entry entry) {
}
