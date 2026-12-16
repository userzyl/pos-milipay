package com.pay.milipay.settle.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;
@TableName("split_receiver")
public class SplitReceiverPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String receiverNo; public String tenantId; public String merchantNo; public String receiverType;
 public String authStatus; public String authRef; public Integer channelCapBp; public Integer merchantCapBp;
 public Integer riskCapBp; public Integer effectiveCapBp; public String status;
 /** V105（S07 / §10.2）：审核与准入、实名/税务补列。 */
 public String reviewStatus; public String receiverName; public String businessLicenseNo;
 public String corporateAccountNoMask; public String idCardNoMask; public String bankCardNoMask;
 public Integer faceVerified; public String taxWithholdType; public String taxWithholdBy;
 public String taxReceiptRef; public Long annualCapFen; public Long yearSplitTotalFen;
}
