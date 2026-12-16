package com.pay.milipay.govern.service;

import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import java.util.List;

public interface ApprovalService {

    public record CreateCommand(String bizType, String refNo, String tenantId, Long amount,
                                String submitter, List<String> roleCodes,
                                String title, String content) {
    }
    public ApprovalOrderPO create(CreateCommand command);
    public ApprovalOrderPO submit(String approvalNo);
    /**
     * 审批决定。approverRoles 为当前操作人角色集合，必须与当前节点 role_code 匹配
     * （02/06 §4 审批边界：复核人与节点角色一致；B6B-P3-4）。
     *
     * <p>S09 互斥校验（§15.1）：① 发起人 ≠ 审批人（submitter 取自 approval_order）；
     * ② 同角色组互斥——同一 roleCode 的串行节点，上一节点审批人与本节点审批人
     * 不得为同一账号。</p>
     */
    public ApprovalOrderPO decide(String approvalNo, String approver, List<String> approverRoles,
                                  String decision, String comment);
    public ApprovalOrderPO markExecuted(String approvalNo);
    public ApprovalOrderPO require(String approvalNo);
}
