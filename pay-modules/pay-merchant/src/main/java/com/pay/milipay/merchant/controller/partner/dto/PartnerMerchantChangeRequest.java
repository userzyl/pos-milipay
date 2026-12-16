package com.pay.milipay.merchant.controller.partner.dto;


/**
 * 服务商发起商户变更请求。
 *
 * @param mchNo          商户号（必填，必须属于当前服务商）
 * @param changeType     SUBJECT / SETTLE_ACCOUNT / RATE / STORE（必填）
 * @param materialDocRef 资料引用（必填）
 * @param rateVersionNo  费率版本（费率类变更必填，其它可空）
 */
public record PartnerMerchantChangeRequest(String mchNo, String changeType,
                                           String materialDocRef, String rateVersionNo) {
}
