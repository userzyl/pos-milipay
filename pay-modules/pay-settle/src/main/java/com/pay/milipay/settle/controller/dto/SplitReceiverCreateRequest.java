package com.pay.milipay.settle.controller.dto;

/** 分账接收方建档请求（V105 / §10.2）；证件号/银行卡为原文，服务端掩码落库。 */
public record SplitReceiverCreateRequest(String tenantId, String receiverNo, String receiverType,
                                         String merchantNo, String receiverName,
                                         String businessLicenseNo, String corporateAccountNo,
                                         String idCardNo, String bankCardNo, Boolean faceVerified,
                                         String taxWithholdType, String taxWithholdBy, Long annualCapFen,
                                         Integer channelCapBp, Integer merchantCapBp, Integer riskCapBp,
                                         String authRef) {
}
