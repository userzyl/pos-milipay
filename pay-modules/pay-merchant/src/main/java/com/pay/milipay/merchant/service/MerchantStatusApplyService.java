package com.pay.milipay.merchant.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 商户停用 / 恢复申请（§6.13.2，服务商侧唯一合法停用路径）。
 *
 * <p>与 {@link DeactivationService} 的分工：作业链负责"审批通过后怎么执行"；
 * 本服务负责"申请单怎么填、影响面怎么预览、怎么撤回/恢复"。申请单复用
 * {@code deactivate_order}（apply_type=SUSPEND/RESTORE），审批前商户状态不变。</p>
 */
public interface MerchantStatusApplyService {

    /** 影响面预览（系统计算，不信任前端传的数）。 */
    record PreviewRow(String mchNo, String mchName, String tenantId, long inflightCount,
                      long inflightAmountFen, long unsettledRefundFen, long unsettledSplitFen,
                      int openDispute, String pendingApplyNo) {
    }

    /** 申请入参：附件/拟生效时间/通知方式为必填（§6.13.2 表单必填）。 */
    record ApplyCommand(String tenantId, String mchNo, String applyType, String reasonCode,
                        String reason, String attachments, LocalDateTime plannedEffectiveAt,
                        String notifyMethod, boolean impactConfirmed, boolean inFlightConfirmed,
                        String submitter, String applicantRole, String approvalNo) {
    }

    /** 申请结果：同一商户已有在途申请时返回原单号（reused=true）。 */
    record ApplyResult(String opNo, String status, boolean reused) {
    }

    PreviewRow preview(String tenantId, String mchNo);

    List<PreviewRow> previewBatch(List<String> mchNos, String tenantId, String spTenantId);

    ApplyResult apply(ApplyCommand command);

    ApplyResult withdraw(String opNo, String reason, String operator, String spTenantId);

    /** 平台复核恢复申请：通过则商户状态回 ACTIVE。 */
    ApplyResult approveRestore(String opNo, boolean approved, String remark, String operator);
}
