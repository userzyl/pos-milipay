package com.pay.milipay.reverse.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** dispute_case（26 T-45）：投诉/拒付/冻结/监管，首响 24h。 */
@TableName("dispute_case")
public class DisputeCasePO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String caseNo;
    public String tenantId;
    public String caseType;
    public String payNo;
    public Long frozenAmount;
    public String sourceRef;
    public LocalDateTime firstRespDeadline;
    public LocalDateTime firstRespAt;
    public String evidenceRef;
    public String status;
    public String conclusion;
    public Long releasedAmount;
    public Long deductedAmount;
    public LocalDateTime closedAt;
}
