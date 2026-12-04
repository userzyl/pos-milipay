package com.pay.milipay.boot.security;

/**
 * 租户租约校验。租户停用/注销即拒绝（02/06 §3.3 第 4 步）。
 * P2-01 由 tenant_lease 表实现；当前为进程内骨架。
 */
public interface TenantLeaseStore {

    boolean active(String tenantId);
}
