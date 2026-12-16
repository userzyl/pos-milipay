package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** KYC 尽调主档（CHN-07）。 */
@TableName("kyc")
public class KycPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String kycNo;
    public String tenantId;
    public String mchNo;
    public String spNo;
    public String legalName;
    public String legalIdType;
    public String legalIdCipher;
    public String legalIdTail;
    public String contactName;
    public String contactPhoneTail;
    public String status;
    public String screeningStatus;
    public String screeningRef;
    public String riskLevel;
    public String conclusion;
    public String rejectReason;
    public java.time.LocalDateTime submittedAt;
    public String reviewedBy;
    public java.time.LocalDateTime reviewedAt;
    public java.time.LocalDateTime nextReviewAt;
}
