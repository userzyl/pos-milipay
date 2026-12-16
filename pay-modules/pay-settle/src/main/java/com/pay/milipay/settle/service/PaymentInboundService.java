package com.pay.milipay.settle.service;

/**
 * 支付成功入账（17T §4：收款分录）。
 *
 * <p>借 1101 应收渠道款（用户实付）／贷 2001 应付商户结算款（净额）＋贷 4001 手续费收入（商户手续费）。
 * 资金侧只增加商户账户可用余额（净额），平台侧科目只落分录、不建子账。</p>
 */
public interface PaymentInboundService {

    String BIZ_TYPE = "PAY_IN";

    /**
     * 幂等入账：以 voucher(ref_no=payNo, biz_type=PAY_IN) 去重，重复调用不重复记账。
     *
     * @param paidFen 用户实付金额（分）
     * @param feeFen  商户手续费（分），不得大于实付
     * @return true 表示账已落（本次新入账或幂等命中既有凭证）
     */
    boolean postPayIn(String tenantId, String mchNo, String payNo, long paidFen, long feeFen);
}
