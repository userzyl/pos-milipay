package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.domain.release.ApprovalEscalation;
import com.pay.milipay.govern.repository.ApprovalNodeRepository;
import com.pay.milipay.govern.repository.ApprovalOrderRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.model.ApprovalNodePO;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.service.ApprovalEscalationService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * §15.1（第 3213 行）审批节点超时升级实现。
 *
 * <p>只扫 {@code APPROVING} 单据的节点：DRAFT 尚未开始、已终态单据无需升级。
 * 已决节点与已升级节点由 {@link ApprovalEscalation#evaluate} 排除，避免重复升级把单据无限上推。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ApprovalEscalationServiceImpl implements ApprovalEscalationService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalEscalationServiceImpl.class);

    /** 单次扫描上限，防止积压时一次拉爆内存。 */
    private static final int MAX_SCAN = 500;

    private final ApprovalOrderRepository orderRepository;
    private final ApprovalNodeRepository nodeRepository;

    public ApprovalEscalationServiceImpl(ApprovalOrderRepository orderRepository,
                                         ApprovalNodeRepository nodeRepository) {
        this.orderRepository = orderRepository;
        this.nodeRepository = nodeRepository;
    }

    @Override
    public ScanResult scan(LocalDateTime now) {
        if (now == null) {
            return ScanResult.empty();
        }
        List<ApprovalOrderPO> approving = orderRepository.selectList(
                new Query<ApprovalOrderPO>().eq("status", "APPROVING").last("LIMIT " + MAX_SCAN));
        if (approving == null || approving.isEmpty()) {
            return ScanResult.empty();
        }
        Set<String> approvalNos = new HashSet<>();
        for (ApprovalOrderPO order : approving) {
            approvalNos.add(order.approvalNo);
        }
        List<ApprovalNodePO> nodes = nodeRepository.selectList(
                new Query<ApprovalNodePO>().in("approval_no", approvalNos).isNull("decided_at"));
        if (nodes == null || nodes.isEmpty()) {
            return ScanResult.empty();
        }
        int scanned = 0;
        int escalated = 0;
        List<String> skipped = new ArrayList<>();
        for (ApprovalNodePO node : nodes) {
            scanned++;
            ApprovalEscalation.NodeState state = toState(node);
            ApprovalEscalation.Decision decision = ApprovalEscalation.evaluate(state, now);
            if (!decision.shouldEscalate()) {
                // 只记录非"未超阈值"的原因，避免正常节点刷日志
                if (!decision.reason().startsWith("停留")) {
                    skipped.add(node.nodeNo + ":" + decision.reason());
                }
                continue;
            }
            node.escalatedAt = now;
            node.escalateTo = ApprovalEscalation.escalateTargetRole(node.roleCode);
            node.roleCode = node.escalateTo;
            nodeRepository.updateById(node);
            escalated++;
        }
        if (escalated > 0) {
            log.warn("审批节点超时升级: escalated={}（§15.1 第 3213 行）", escalated);
        }
        return new ScanResult(scanned, escalated, skipped);
    }

    @Override
    public ApprovalEscalation.Decision evaluate(ApprovalEscalation.NodeState node, LocalDateTime now) {
        return ApprovalEscalation.evaluate(node, now);
    }

    /** 进程内轮询；生产可切 XXL-JOB（与 ReceiptOverdueAlertService 同口径）。 */
    @Scheduled(fixedDelayString = "${pay.govern.approval-escalate-ms:600000}")
    public void poll() {
        try {
            scan(LocalDateTime.now());
        } catch (RuntimeException e) {
            log.warn("审批节点超时升级扫描失败", e);
        }
    }

    private static ApprovalEscalation.NodeState toState(ApprovalNodePO node) {
        return new ApprovalEscalation.NodeState(node.nodeNo, node.approvalNo,
                node.seq == null ? 0 : node.seq, node.roleCode, node.approver,
                node.enteredAt, node.createdAt, node.decidedAt, node.escalatedAt, node.escalateTo);
    }
}
