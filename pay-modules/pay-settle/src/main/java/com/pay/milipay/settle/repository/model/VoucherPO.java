package com.pay.milipay.settle.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** voucher（26 T-50）：一组分录一张凭证，不平不落库。 */
@TableName("voucher")
public class VoucherPO {
    @TableId(value="id", type=IdType.AUTO) public Long id;
    public Integer version; public LocalDateTime createdAt; public LocalDateTime updatedAt;
    public String createdBy; public String updatedBy; public String traceId;
    public String voucherNo; public String tenantId; public String bizType; public String refNo;
    public Integer entryCnt; public Long debitTotal; public Long creditTotal;
    public Integer balanced; public String period; public LocalDateTime postedAt;
}
