package com.pay.milipay.contracts.govern;

/**
 * 审批单交叉校验契约（P1-17）。
 *
 * <p>为什么必须查库：保证金抵扣/退还、转签完成等入口此前只对 approvalNo 做
 * 非空校验，审批单号可伪造绕过审批。任何业务单在执行审批敏感动作前，
 * 必须用本契约与 {@code approval_order} 表交叉验证：
 * 审批单<b>存在</b>、状态为 <b>APPROVED</b>、且 {@code ref_no} 与本次业务单号一致。</p>
 *
 * <p>统一拒绝（fail-closed）：审批单不存在、非 APPROVED、ref_no 不匹配、
 * 或校验服务未装配，一律拒绝且不区分原因文案——"审批单无效或未通过"。</p>
 */
public interface ApprovalApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 校验审批单与本次业务单的绑定关系。
     *
     * @param refType    业务类型（须与 approval_order.biz_type 一致）；可为 null，null 时不比对类型
     * @param refNo      本次业务单号（须与 approval_order.ref_no 一致，且不得为空）
     * @param approvalNo 审批单号（不得为空）
     * @throws com.pay.milipay.common.error.BizException 任一条件不满足或服务不可用时统一拒绝
     */
    void assertApproved(String refType, String refNo, String approvalNo);

    /**
     * 创建审批单（S09 审批中心补齐）：供业务模块在发起审批敏感动作前落审批单，
     * 状态为 DRAFT；提交（submit）与节点决策仍走治理域审批流。
     *
     * @param command 业务类型 / 关联单号 / 租户 / 金额 / 发起人 / 串行节点角色 / 标题 / 内容摘要
     * @return 审批单号（approval_no）
     * @throws com.pay.milipay.common.error.BizException 参数缺失或服务不可用
     */
    String createApproval(CreateCommand command);

    /**
     * 两段式发起幂等去重（39 号清单遗留 5）：按业务类型 + 业务单号查"未决审批单"，
     * 存在 DRAFT / APPROVING / APPROVED（已批未执行）即返回其审批单号，否则返回 null。
     *
     * <p>口径：EXECUTED（已执行防重放）与 REJECTED（已驳回）不算未决——前者业务已完成，
     * 后者允许重新发起。调用方（保证金抵扣/退还、转签完成、撤销报备、存量分润等
     * 两段式发起点）在 {@link #createApproval} 之前先查本方法：已有未决单直接复用
     * 单号返回提示，不得重复建 DRAFT 堆积审批单。</p>
     *
     * @param bizType 业务类型（approval_order.biz_type）；可为 null，null 时不比对类型
     * @param refNo   业务单号（approval_order.ref_no，不得为空）
     * @return 未决审批单号；无未决单或参数为空返回 null
     */
    default String findPendingByRef(String bizType, String refNo) {
        return null;
    }

    /**
     * 审批单执行防重放（S09 / §15.1）：业务动作执行成功后把审批单置 EXECUTED。
     * 之后再用同一审批单号做 {@link #assertApproved} 会因状态非 APPROVED 被拒绝，
     * 杜绝"一张已批单重复执行多次"的重放。只允许从 APPROVED 迁移，其余状态抛异常。
     *
     * @param approvalNo 审批单号
     * @throws com.pay.milipay.common.error.BizException 单不存在或状态非 APPROVED
     */
    void markExecuted(String approvalNo);

    /** 创建审批单入参。refType 对应 approval_order.biz_type；roleCodes 为串行节点角色序列。 */
    record CreateCommand(String bizType, String refNo, String tenantId, Long amount,
                         String submitter, java.util.List<String> roleCodes,
                         String title, String content) {
    }
}
