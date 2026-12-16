package com.pay.milipay.settle.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** account（26 T-47）：账户主档。 */
@TableName("account")
public class AccountPO {
    @TableId(value="id", type=IdType.AUTO) public Long id;
    public Integer version; public LocalDateTime createdAt; public LocalDateTime updatedAt;
    public String createdBy; public String updatedBy; public String traceId;
    public String accountNo; public String tenantId; public String accountType;
    public String ownerNo; public String currency; public String status;
    public LocalDateTime openedAt; public LocalDateTime closedAt; public String remark;
}
