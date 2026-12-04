package com.pay.milipay.govern.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.entity.ApprovalNodePO;
import com.pay.milipay.govern.entity.ApprovalOrderPO;
import com.pay.milipay.govern.mapper.ApprovalNodeMapper;
import com.pay.milipay.govern.mapper.ApprovalOrderMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 审批流（P2-12）：串行节点，通过到最后一个节点置 APPROVED；驳回必须有意见；
 * 审批通过只代表可执行，业务执行后由调用方置 EXECUTED。
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ApprovalService {

    private final ApprovalOrderMapper orderMapper;
    private final ApprovalNodeMapper nodeMapper;

    public ApprovalService(ApprovalOrderMapper orderMapper, ApprovalNodeMapper nodeMapper) {
        this.orderMapper = orderMapper;
        this.nodeMapper = nodeMapper;
    }

    public record CreateCommand(String bizType, String refNo, String tenantId, Long amount,
                                String submitter, List<String> roleCodes) {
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
    public ApprovalOrderPO decide(String approvalNo, String approver, String decision, String comment) {
        ApprovalOrderPO order = require(approvalNo);
        if (!"APPROVING".equals(order.status) || order.currentNode == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        ApprovalNodePO node = nodeMapper.selectOne(new QueryWrapper<ApprovalNodePO>()
                .eq("approval_no", approvalNo).eq("seq", order.currentNode).last("LIMIT 1"));
        if (node == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"APPROVE".equals(decision) && !"REJECT".equals(decision)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "决策必须是 APPROVE/REJECT");
        }
        if ("REJECT".equals(decision) && (comment == null || comment.isBlank())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "驳回必须填写意见");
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
            List<ApprovalNodePO> all = nodeMapper.selectList(new QueryWrapper<ApprovalNodePO>()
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
        ApprovalOrderPO order = orderMapper.selectOne(new QueryWrapper<ApprovalOrderPO>()
                .eq("approval_no", approvalNo).last("LIMIT 1"));
        if (order == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return order;
    }
}
