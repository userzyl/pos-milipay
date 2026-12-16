package com.pay.milipay.settle.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** account_flow（26 T-49）：一次变动一行，记录前/后余额。 */
@TableName("account_flow")
public class AccountFlowPO {
    @TableId(value="id", type=IdType.AUTO) public Long id;
    public Integer version; public LocalDateTime createdAt; public LocalDateTime updatedAt;
    public String createdBy; public String updatedBy; public String traceId;
    public String flowNo; public String accountNo; public String tenantId; public String bizType;
    public String direction; public Long amount;
    public Long availableBefore; public Long availableAfter;
    public Long frozenBefore; public Long frozenAfter;
    public Long inTransitBefore; public Long inTransitAfter;
    public String refNo; public String reasonCode; public String operator; public String reviewer;
    public String dictVersion; public String ruleVersion; public LocalDateTime occurredAt;

    /** V105：冻结到期时刻（仅冻结类流水写入），T-FREEZE-EXPIRE 巡检依据。 */
    public LocalDateTime freezeExpiresAt;
}
