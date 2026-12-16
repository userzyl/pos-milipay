package com.pay.milipay.settle.controller.dto;

import com.pay.milipay.settle.repository.model.SplitReceiverPO;
import java.util.List;

/** 分账接收方 VO；敏感字段只出掩码。 */
public class SplitReceiverVo {

    public Long id;
    public Integer version;
    public String receiverNo;
    public String tenantId;
    public String merchantNo;
    public String receiverType;
    public String receiverName;
    public String reviewStatus;
    public String authStatus;
    public String authRef;
    public String businessLicenseNo;
    public String corporateAccountNoMask;
    public String idCardNoMask;
    public String bankCardNoMask;
    public Integer faceVerified;
    public String taxWithholdType;
    public String taxWithholdBy;
    public String taxReceiptRef;
    public Long annualCapFen;
    public Long yearSplitTotalFen;
    public Integer channelCapBp;
    public Integer merchantCapBp;
    public Integer riskCapBp;
    public Integer effectiveCapBp;
    public String status;

    public static SplitReceiverVo of(SplitReceiverPO src) {
        if (src == null) {
            return null;
        }
        SplitReceiverVo v = new SplitReceiverVo();
        v.id = src.id;
        v.version = src.version;
        v.receiverNo = src.receiverNo;
        v.tenantId = src.tenantId;
        v.merchantNo = src.merchantNo;
        v.receiverType = src.receiverType;
        v.receiverName = src.receiverName;
        v.reviewStatus = src.reviewStatus;
        v.authStatus = src.authStatus;
        v.authRef = src.authRef;
        v.businessLicenseNo = src.businessLicenseNo;
        v.corporateAccountNoMask = src.corporateAccountNoMask;
        v.idCardNoMask = src.idCardNoMask;
        v.bankCardNoMask = src.bankCardNoMask;
        v.faceVerified = src.faceVerified;
        v.taxWithholdType = src.taxWithholdType;
        v.taxWithholdBy = src.taxWithholdBy;
        v.taxReceiptRef = src.taxReceiptRef;
        v.annualCapFen = src.annualCapFen;
        v.yearSplitTotalFen = src.yearSplitTotalFen;
        v.channelCapBp = src.channelCapBp;
        v.merchantCapBp = src.merchantCapBp;
        v.riskCapBp = src.riskCapBp;
        v.effectiveCapBp = src.effectiveCapBp;
        v.status = src.status;
        return v;
    }

    public static List<SplitReceiverVo> ofList(List<SplitReceiverPO> src) {
        return src == null ? List.of() : src.stream().map(SplitReceiverVo::of).toList();
    }
}
