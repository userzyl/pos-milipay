package com.pay.milipay.settle.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** payout_receipt（S07）：划付回单核对，不新增划付状态值。 */
@TableName("payout_receipt")
public class PayoutReceiptPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String tenantId;
    public String payoutNo;
    /** 0=待核对，1=已核对 */
    public Integer matched;
    public LocalDateTime receivedAt;
    public String remark;

    /** §10.7 回单七要素：指令号 / 金额 / 收款户名 / 账号 / 状态 / 机构流水号 / 时间。 */
    public String receiptNo;
    public String instructionNo;
    public Long receiptAmount;
    public String payeeName;
    public String payeeAccountNoMask;
    public String receiptStatus;
    public String institutionSerialNo;
    public LocalDateTime receiptTime;
    /** 七要素比对不一致项（逗号分隔）；为空表示全部一致。 */
    public String mismatchFields;
}
