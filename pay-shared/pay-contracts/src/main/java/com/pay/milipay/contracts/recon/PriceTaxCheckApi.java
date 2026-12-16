package com.pay.milipay.contracts.recon;

/**
 * 价税巡检记录契约（FIN-04）：开票/结算成功时写入应计与实计税，FAIL 阻断结算。
 */
public interface PriceTaxCheckApi {

    String CONTRACT_VERSION = "v1";

    void record(String tenantId, String period, String bizType, String billNo,
                long expectedTax, long actualTax);
}
