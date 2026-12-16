package com.pay.milipay.channel.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * source_status_log（V19 / §4.10.2）：号源状态流转记录。
 *
 * <p>只增不改：每次状态变更记录操作人、原因与影响单量，供审计回答
 * “谁在什么时候因为什么改了这个号源”。</p>
 */
@TableName("source_status_log")
public class SourceStatusLogPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    /** created_at */
    public java.time.LocalDateTime createdAt;

    /** source_no */
    public String sourceNo;

    /** from_status */
    public String fromStatus;

    /** to_status */
    public String toStatus;

    /** operator */
    public String operator;

    /** reason */
    public String reason;

    /** impact_count：变更时在途笔数 */
    public Long impactCount;

    /** trace_id */
    public String traceId;
}
