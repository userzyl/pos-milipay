package com.pay.milipay.contracts.recon;

/**
 * 对账只读契约。对账不得写交易状态，状态修正只能走 TradeStatusFixApi。
 */
public interface ReconApi {
    String CONTRACT_VERSION = "v1";
}
