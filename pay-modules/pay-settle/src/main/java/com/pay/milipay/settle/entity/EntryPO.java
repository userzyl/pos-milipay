package com.pay.milipay.settle.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** entry（26 T-51）：借贷分录。 */
@TableName("entry")
public class EntryPO {
    @TableId(value="id", type=IdType.AUTO) public Long id;
    public Integer version; public LocalDateTime createdAt; public LocalDateTime updatedAt;
    public String createdBy; public String updatedBy; public String traceId;
    public String entryNo; public String voucherNo; public String tenantId; public String accountCode;
    public Long debit; public Long credit; public String summary; public String refNo;
    public LocalDateTime occurredAt;
}
