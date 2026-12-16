package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** 商户风险初评（CHN-07）。 */
@TableName("merchant_risk_assessment")
public class MerchantRiskAssessmentPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String assessmentNo;
    public String tenantId;
    public String mchNo;
    public String kycNo;
    public String entryMode;
    public String categoryCode;
    public Integer score;
    public String riskLevel;
    public String factorsJson;
    public String conclusion;
    public String status;
    public String assessedBy;
    public java.time.LocalDateTime assessedAt;
    public java.time.LocalDateTime nextReviewAt;
}
