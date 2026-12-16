package com.pay.milipay.govern.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.ApprovalApi;
import com.pay.milipay.govern.repository.ApprovalOrderRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.service.ApprovalService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 审批单交叉校验（P1-17）：与 approval_order 表核对，杜绝伪造审批单号。
 *
 * <p>查询模式复用 {@code GovernQueryServiceImpl#closeTenant}（:218-228）的
 * 存在 + status=APPROVED + ref_no 匹配三段校验；这里抽成跨模块可复用契约。</p>
 *
 * <p>S09 扩展：{@link #createApproval(CreateCommand)} 供业务模块在发起审批敏感动作前
 * 创建 APPROVAL 单（DRAFT），由后续"接线批"把各业务入口改走审批单。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ApprovalGateServiceImpl implements ApprovalApi {

    private final ApprovalOrderRepository orderMapper;
    private final ApprovalService approvalService;

    public ApprovalGateServiceImpl(ApprovalOrderRepository orderMapper) {
        this(orderMapper, null);
    }

    /** 生产构造（Spring 装配用）：多构造必须显式标注。 */
    @org.springframework.beans.factory.annotation.Autowired
    public ApprovalGateServiceImpl(ApprovalOrderRepository orderMapper,
                                   ApprovalService approvalService) {
        this.orderMapper = orderMapper;
        this.approvalService = approvalService;
    }

    @Override
    public void assertApproved(String refType, String refNo, String approvalNo) {
        ApprovalOrderPO order = approvalOrder(approvalNo);
        if (order == null
                || refNo == null || refNo.isBlank()
                || order.refNo == null || !refNo.equals(order.refNo)
                || !"APPROVED".equals(order.status)
                || (refType != null && !refType.isBlank() && !refType.equals(order.bizType))) {
            throw reject();
        }
    }

    /** 两段式发起幂等去重（39 号清单遗留 5）：DRAFT/APPROVING/APPROVED 视为未决，返回最新一单。 */
    @Override
    public String findPendingByRef(String bizType, String refNo) {
        if (refNo == null || refNo.isBlank()) {
            return null;
        }
        Query<ApprovalOrderPO> query = new Query<ApprovalOrderPO>()
                .eq("ref_no", refNo)
                .in("status", java.util.List.of("DRAFT", "APPROVING", "APPROVED"));
        if (bizType != null && !bizType.isBlank()) {
            query.eq("biz_type", bizType);
        }
        ApprovalOrderPO order = orderMapper.selectOne(query.orderByDesc("id").last("LIMIT 1"));
        if (order == null) {
            return null;
        }
        // 防御：EXECUTED（已执行防重放）/ REJECTED（已驳回）不算未决（SQL 已过滤，Java 再兜一层）
        if (!java.util.List.of("DRAFT", "APPROVING", "APPROVED").contains(order.status)) {
            return null;
        }
        return order.approvalNo;
    }

    @Override
    public String createApproval(CreateCommand command) {
        if (approvalService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "审批服务未装配，无法创建审批单");
        }
        return approvalService.create(new ApprovalService.CreateCommand(
                command.bizType(), command.refNo(), command.tenantId(), command.amount(),
                command.submitter(), command.roleCodes(), command.title(), command.content()))
                .approvalNo;
    }

    /** S09：执行后防重放——APPROVED → EXECUTED；审批服务未装配时拒绝。 */
    @Override
    public void markExecuted(String approvalNo) {
        if (approvalService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "审批服务未装配，无法回写执行状态");
        }
        approvalService.markExecuted(approvalNo);
    }

    private ApprovalOrderPO approvalOrder(String approvalNo) {
        if (approvalNo == null || approvalNo.isBlank()) {
            return null;
        }
        return orderMapper.selectOne(new Query<ApprovalOrderPO>()
                .eq("approval_no", approvalNo).last("LIMIT 1"));
    }

    /** 统一拒绝：不区分"不存在/未通过/不匹配"，避免向调用方泄漏审批单存在性。 */
    private static BizException reject() {
        return new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "审批单无效或未通过");
    }
}
