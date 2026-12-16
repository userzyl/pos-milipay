package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** 受益所有人（CHN-07）。 */
@TableName("beneficial_owner")
public class BeneficialOwnerPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String tenantId;
    public String mchNo;
    public String kycNo;
    public String ownerName;
    public String ownerIdType;
    public String ownerIdCipher;
    public String ownerIdTail;
    public String nationality;
    public Integer ownershipBp;
    public Integer controller;
    public String screeningStatus;
    public String screeningRef;
    public String status;
}
