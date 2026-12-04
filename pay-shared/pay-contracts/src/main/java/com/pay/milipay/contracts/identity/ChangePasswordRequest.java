package com.pay.milipay.contracts.identity;

/**
 * 修改密码入参；新密码至少 8 位，改密后旧会话全部失效。
 */
public record ChangePasswordRequest(String oldPassword, String newPassword) {
}
