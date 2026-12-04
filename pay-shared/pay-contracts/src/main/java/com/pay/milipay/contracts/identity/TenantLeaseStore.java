package com.pay.milipay.contracts.identity;

/**
 * 租户租约校验。租户停用/注销即拒绝（02/06 §3.3 第 4 步）。
 */
public interface TenantLeaseStore {

    boolean active(String tenantId);
}
