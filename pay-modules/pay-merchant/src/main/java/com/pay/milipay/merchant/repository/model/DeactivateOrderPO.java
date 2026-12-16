package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** deactivate_order（V56 / §5.5）：四类主体停用作业单。 */
@TableName("deactivate_order")
public class DeactivateOrderPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String opNo;
    public String subjectType;
    public String deactivateType;
    public String tenantId;
    public String subjectNo;
    public Integer stage;
    public String status;
    public String reasonCode;
    public String reason;
    public String submitter;
    public String approver;
    public String reviewer;
    public String applicantRole;
    public LocalDateTime frozenAt;
    public String inflightJson;
    public Integer inflightOwnerOk;
    public String declarationJson;
    public String holderJson;
    public String reportJson;
    public LocalDateTime readonlyAt;
    public Integer closeCombineRequired;
    public Integer combineClosed;
    public Integer settlementCleared;
    public String approvalNo;
    public String remark;

    // ---- §6.13.2 停用申请必填项（租户/平台库 v20） ----
    /** SUSPEND / RESTORE（恢复申请复用同一作业单表，审批口径不同）。 */
    public String applyType;
    /** 事实依据附件（逗号分隔对象存储引用）。 */
    public String attachments;
    /** 拟生效时间。 */
    public LocalDateTime plannedEffectiveAt;
    /** 通知方式。 */
    public String notifyMethod;
    /** 撤回时刻（审批通过前可撤回）。 */
    public LocalDateTime withdrawnAt;
}
