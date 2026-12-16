package com.pay.milipay.channel.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * source_migration（V19 / §4.8）：号源迁移/换绑单。
 *
 * <p>归属变更只能经审批执行；不允许原地改 {@code owner_tenant_id}。
 * {@code channelReapplyStatus} 在真实渠道重报备回执接入前固定为
 * {@code PENDING_REAPPLY}，不得伪造"已报备"。</p>
 */
@TableName("source_migration")
public class SourceMigrationPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;

    /** migration_no：迁移单号 */
    public String migrationNo;

    /** source_no：原号源 */
    public String sourceNo;

    /** channel_code：渠道（迁移不换渠道） */
    public String channelCode;

    /** from_owner_tenant_id：原归属租户 */
    public String fromOwnerTenantId;

    /** from_sp_no：原归属服务商号 */
    public String fromSpNo;

    /** target_sp_no：目标服务商号 */
    public String targetSpNo;

    /** initiator：发起人 */
    public String initiator;

    /** reason：迁移原因 */
    public String reason;

    /** effective_at：生效时间（审批通过时写入） */
    public java.time.LocalDateTime effectiveAt;

    /** affected_order_count：影响订单数（发起时在途） */
    public Long affectedOrderCount;

    /** PENDING_APPROVAL / APPROVED / REJECTED / CANCELLED */
    public String status;

    /** approver */
    public String approver;

    /** approved_at */
    public java.time.LocalDateTime approvedAt;

    /** channel_reapply_status：渠道重报备状态 */
    public String channelReapplyStatus;

    /** remark */
    public String remark;
}
