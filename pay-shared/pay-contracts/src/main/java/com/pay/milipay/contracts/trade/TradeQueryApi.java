package com.pay.milipay.contracts.trade;

/**
 * 交易只读/状态修正契约。结算、对账、通知只通过本契约读取交易状态。
 */
public interface TradeQueryApi {
    String CONTRACT_VERSION = "v1";
}
