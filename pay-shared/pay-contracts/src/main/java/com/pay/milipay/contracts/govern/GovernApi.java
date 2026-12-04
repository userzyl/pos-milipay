package com.pay.milipay.contracts.govern;

/**
 * 治理契约。审批通过只发事件，由业务模块执行并回写。
 */
public interface GovernApi {
    String CONTRACT_VERSION = "v1";
}
