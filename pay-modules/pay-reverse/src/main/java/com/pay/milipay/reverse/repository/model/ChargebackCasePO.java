package com.pay.milipay.reverse.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** chargeback_case（26 T-46）：拒付与举证时效。 */
@TableName("chargeback_case")
public class ChargebackCasePO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String caseNo;
    public String payNo;
    public String tenantId;
    public String channelCode;
    public String channelCaseNo;
    public Long amount;
    public String reasonCode;
    public LocalDateTime evidenceDeadline;
    public LocalDateTime evidenceSubmittedAt;
    public String result;
    public String liability;
    public LocalDateTime closedAt;
    public String status;
}
