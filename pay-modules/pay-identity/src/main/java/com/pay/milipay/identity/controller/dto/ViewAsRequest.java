package com.pay.milipay.identity.controller.dto;

/**
 * 只看/代操作进入退出请求（§15.2）。
 *
 * @param targetTenantId 被代理租户
 * @param action         ENTER / EXIT
 * @param password       当前账号密码（二次验证）
 * @param reason         代操作原因（进入必填）
 * @param approvalNo     双人复核通过后的代操作审批单号（进入必填）
 * @param scopeJson      本次代操作范围快照（脱敏后落库）
 */
public record ViewAsRequest(String targetTenantId, String action, String password, String reason,
                            String approvalNo, String scopeJson) {

    /** 兼容旧调用（只读查看，无审批单号）。 */
    public ViewAsRequest(String targetTenantId, String action, String password) {
        this(targetTenantId, action, password, null, null, null);
    }
}
