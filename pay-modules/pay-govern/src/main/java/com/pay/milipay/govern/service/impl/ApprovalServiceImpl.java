package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.model.ApprovalNodePO;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.repository.ApprovalNodeRepository;
import com.pay.milipay.govern.repository.ApprovalOrderRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 审批流（P2-12）：串行节点，通过到最后一个节点置 APPROVED；驳回必须有意见；
 * 审批通过只代表可执行，业务执行后由调用方置 EXECUTED。
 *
 * <p>S09 审批中心补齐：创建支持标题/内容（V103 列）；decide 增加互斥校验——
 * 发起人≠审批人、同角色组串行节点不得同一账号（§15.1）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ApprovalServiceImpl implements ApprovalService {

    private final ApprovalOrderRepository orderMapper;
    private final ApprovalNodeRepository nodeMapper;

    public ApprovalServiceImpl(ApprovalOrderRepository orderMapper, ApprovalNodeRepository nodeMapper) {
        this.orderMapper = orderMapper;
        this.nodeMapper = nodeMapper;
    }

    public ApprovalOrderPO create(CreateCommand command) {
        if (command == null || command.bizType() == null || command.refNo() == null
                || command.submitter() == null || command.roleCodes() == null
                || command.roleCodes().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ApprovalOrderPO order = new ApprovalOrderPO();
        order.approvalNo = "AP" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        order.bizType = command.bizType();
        order.refNo = command.refNo();
        order.tenantId = command.tenantId();
        order.amount = command.amount();
        order.title = command.title();
        order.content = command.content();
        order.status = "DRAFT";
        order.submitter = command.submitter();
        orderMapper.insert(order);
        for (int i = 0; i < command.roleCodes().size(); i++) {
            ApprovalNodePO node = new ApprovalNodePO();
            node.nodeNo = "AN" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
            node.approvalNo = order.approvalNo;
            node.seq = i + 1;
            node.roleCode = command.roleCodes().get(i);
            nodeMapper.insert(node);
        }
        return order;
    }

    public ApprovalOrderPO submit(String approvalNo) {
        ApprovalOrderPO order = require(approvalNo);
        if (!"DRAFT".equals(order.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        order.status = "APPROVING";
        order.currentNode = 1;
        order.submittedAt = LocalDateTime.now();
        orderMapper.updateById(order);
        return order;
    }

    /** 串行审批：当前节点通过后进入下一节点；最后一个节点通过置 APPROVED。 */
    public ApprovalOrderPO decide(String approvalNo, String approver, List<String> approverRoles,
                                  String decision, String comment) {
        ApprovalOrderPO order = require(approvalNo);
        if (!"APPROVING".equals(order.status) || order.currentNode == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        ApprovalNodePO node = nodeMapper.selectOne(new Query<ApprovalNodePO>()
                .eq("approval_no", approvalNo).eq("seq", order.currentNode).last("LIMIT 1"));
        if (node == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        // 平台内审批仍受节点角色约束：操作人角色必须命中当前节点 role_code。
        if (approverRoles == null || node.roleCode == null
                || approverRoles.stream().noneMatch(node.roleCode::equals)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "当前账号角色无权审批节点: " + node.roleCode);
        }
        if (!"APPROVE".equals(decision) && !"REJECT".equals(decision)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "决策必须是 APPROVE/REJECT");
        }
        if ("REJECT".equals(decision) && (comment == null || comment.isBlank())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "驳回必须填写意见");
        }
        // S09 互斥校验①（§15.1）：发起人 ≠ 审批人，发起人从 approval_order.submitter 取。
        if (order.submitter != null && !order.submitter.isBlank()
                && order.submitter.equals(approver)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "发起人不得审批自己的审批单");
        }
        // S09 互斥校验②（§15.1）：同一 roleCode 串行节点，上一节点审批人与本节点审批人不得同一账号。
        if (order.currentNode > 1) {
            ApprovalNodePO previous = nodeMapper.selectOne(new Query<ApprovalNodePO>()
                    .eq("approval_no", approvalNo).eq("seq", order.currentNode - 1).last("LIMIT 1"));
            if (previous != null && previous.roleCode != null
                    && previous.roleCode.equals(node.roleCode)
                    && previous.approver != null && previous.approver.equals(approver)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "同角色串行节点不得由同一账号连续审批");
            }
        }
        node.approver = approver;
        node.decision = decision;
        node.comment = comment;
        node.decidedAt = LocalDateTime.now();
        nodeMapper.updateById(node);
        if ("REJECT".equals(decision)) {
            order.status = "REJECTED";
            order.finishedAt = LocalDateTime.now();
        } else {
            List<ApprovalNodePO> all = nodeMapper.selectList(new Query<ApprovalNodePO>()
                    .eq("approval_no", approvalNo).orderByAsc("seq"));
            if (order.currentNode >= all.size()) {
                order.status = "APPROVED";
                order.finishedAt = LocalDateTime.now();
            } else {
                order.currentNode = order.currentNode + 1;
            }
        }
        orderMapper.updateById(order);
        return order;
    }

    public ApprovalOrderPO markExecuted(String approvalNo) {
        ApprovalOrderPO order = require(approvalNo);
        if (!"APPROVED".equals(order.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        order.status = "EXECUTED";
        orderMapper.updateById(order);
        return order;
    }

    public ApprovalOrderPO require(String approvalNo) {
        ApprovalOrderPO order = orderMapper.selectOne(new Query<ApprovalOrderPO>()
                .eq("approval_no", approvalNo).last("LIMIT 1"));
        if (order == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return order;
    }
}
