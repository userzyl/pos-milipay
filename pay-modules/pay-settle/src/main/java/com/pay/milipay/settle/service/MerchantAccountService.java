package com.pay.milipay.settle.service;

/**
 * 商户资金账户开户（17T §1）。
 *
 * <p>退款冻结、支付入账、结算出款都要求 account(tenant_id, account_type='MCH', owner_no=mch_no)
 * 与对应 account_balance 已存在；本服务负责幂等补齐，避免“有交易无账户”。</p>
 */
public interface MerchantAccountService {

    /**
     * 幂等开户：账户或余额已存在时直接返回既有账户号，不重置余额。
     *
     * @return 商户账户号
     */
    String ensureOpen(String tenantId, String mchNo);
}
