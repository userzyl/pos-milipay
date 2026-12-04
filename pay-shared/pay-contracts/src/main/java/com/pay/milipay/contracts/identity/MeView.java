package com.pay.milipay.contracts.identity;

/**
 * /v1/account/me 的账号展示信息。权限/数据域由令牌声明提供。
 */
public record MeView(String userNo, String loginName, String tenantId, String ownerType) {
}
