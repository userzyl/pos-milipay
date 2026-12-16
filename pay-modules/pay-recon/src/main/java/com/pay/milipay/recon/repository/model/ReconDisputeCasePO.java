package com.pay.milipay.recon.repository.model;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;

/** 争议案件（S08 / §9.8：先冻、后证、再定；表 V4 已建）。 */
@TableName("dispute_case")
public class ReconDisputeCasePO {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String caseNo;
    public String tenantId;
    /** COMPLAINT / CHARGEBACK / FREEZE / REGULATOR */
    public String caseType;
    public String payNo;
    public Long frozenAmount;
    public String sourceRef;
    public LocalDateTime firstRespDeadline;
    public LocalDateTime firstRespAt;
    public String evidenceRef;
    /** OPEN / HANDLING / CLOSED */
    public String status;
    public String conclusion;
    public Long releasedAmount;
    public Long deductedAmount;
    public LocalDateTime closedAt;
}
