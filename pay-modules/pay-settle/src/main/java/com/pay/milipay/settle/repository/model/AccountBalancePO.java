package com.pay.milipay.settle.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** account_balance（26 T-48）：余额三列，恒等式 balance = available + frozen + in_transit。 */
@TableName("account_balance")
public class AccountBalancePO {
    @TableId(value="id", type=IdType.AUTO) public Long id;
    public Integer version; public LocalDateTime createdAt; public LocalDateTime updatedAt;
    public String createdBy; public String updatedBy; public String traceId;
    public String accountNo; public String tenantId; public String accountType; public String currency;
    public Long balance; public Long available; public Long frozen; public Long inTransit;
    public String lastFlowNo; public LocalDateTime lastCheckAt;
}
