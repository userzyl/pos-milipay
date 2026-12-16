package com.pay.milipay.risk.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * disposition_record 持久化对象（26 T-126，租户库）。
 *
 * <p>处置只增不改：记录一旦写入不允许更新，到期由 deadline 表达。</p>
 */
@TableName("disposition_record")
public class DispositionRecordPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    /** 乐观锁列，处置记录不更新，保留以符合统一表头 */
    public Integer version;

    public LocalDateTime createdAt;

    public LocalDateTime updatedAt;

    public String createdBy;

    public String updatedBy;

    public String traceId;

    /** 处置单号，唯一 */
    public String dispositionNo;

    /** 租户 */
    public String tenantId;

    /** 商户号 */
    public String mchNo;

    /** 处置人 */
    public String operator;

    /** 处置理由 */
    public String reason;

    /** 限制期限，到期前该处置有效 */
    public LocalDateTime deadline;

    /** MERCHANT / SOURCE / APP */
    public String scope;

    /** 范围值（默认商户号） */
    public String scopeValue;
}
