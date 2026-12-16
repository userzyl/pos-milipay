package com.pay.milipay.contracts.settle;

/**
 * 账户开通契约（M-03）：商户/服务商开通或转正时幂等创建 account 与 account_balance。
 */
public interface AccountOpenApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 幂等开通账户与零余额。
     *
     * @param tenantId    归属租户
     * @param ownerNo     商户号/服务商号
     * @param accountType MCH / SP
     * @return account_no
     */
    String open(String tenantId, String ownerNo, String accountType);
}
