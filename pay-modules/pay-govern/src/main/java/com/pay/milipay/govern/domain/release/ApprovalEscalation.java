package com.pay.milipay.govern.domain.release;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * §15.1（第 3213 行）审批节点停留超 4 小时自动升级上级。
 *
 * <p><b>粒度是节点不是单据</b>：原文"节点停留超 4 小时自动升级上级"。
 * 多节点会签时，第二个节点刚进入还没到 4 小时就不该升级——
 * 用单据 {@code created_at} 计时会把"单据已存在 6 小时"误判成"第二节点超时"。</p>
 *
 * <p><b>防重复升级</b>：{@code escalated_at} 非空即视为已升级，扫描时跳过。
 * 否则每轮扫描都会再升一级，单据会被无限上推。</p>
 */
public final class ApprovalEscalation {

    /** 节点停留阈值（小时）。 */
    public static final int ESCALATE_AFTER_HOURS = 4;

    /** 单节点视图（扫描所需的最小字段）。 */
    public record NodeState(String nodeNo, String approvalNo, int seq, String roleCode,
                            String approver, LocalDateTime enteredAt, LocalDateTime createdAt,
                            LocalDateTime decidedAt, LocalDateTime escalatedAt, String escalateTo) {
    }

    /** 升级判定结果。 */
    public record Decision(boolean shouldEscalate, String reason) {

        public static Decision no(String reason) {
            return new Decision(false, reason);
        }

        public static Decision yes() {
            return new Decision(true, "节点停留超 " + ESCALATE_AFTER_HOURS + " 小时");
        }
    }

    private ApprovalEscalation() {
    }

    /**
     * 节点升级计时起点：优先 {@code entered_at}，缺失时回退 {@code created_at}。
     *
     * <p>回填是为了兼容 {@code entered_at} 列上线前的存量节点——
     * 不能因为新列是 NULL 就让老单据永远不升级。</p>
     */
    public static LocalDateTime timerStart(NodeState node) {
        if (node == null) {
            return null;
        }
        return node.enteredAt() != null ? node.enteredAt() : node.createdAt();
    }

    /** 节点是否已决。 */
    public static boolean decided(NodeState node) {
        return node != null && node.decidedAt() != null;
    }

    /** 节点是否已升级过（防重复）。 */
    public static boolean alreadyEscalated(NodeState node) {
        return node != null && node.escalatedAt() != null;
    }

    /** 节点停留时长；无计时起点返回 {@code null}。 */
    public static Duration dwell(NodeState node, LocalDateTime now) {
        LocalDateTime start = timerStart(node);
        if (start == null || now == null) {
            return null;
        }
        return Duration.between(start, now);
    }

    /**
     * 判定单个节点是否需要升级。
     *
     * <p>三条排除：已决、已升级、计时起点缺失。任一成立都不升级——
     * 已决节点升级没有意义；已升级节点再升会无限上推；无起点无法判断停留时长。</p>
     */
    public static Decision evaluate(NodeState node, LocalDateTime now) {
        if (node == null) {
            return Decision.no("节点为空");
        }
        if (decided(node)) {
            return Decision.no("节点已决，不升级");
        }
        if (alreadyEscalated(node)) {
            return Decision.no("节点已升级过，防重复");
        }
        Duration dwell = dwell(node, now);
        if (dwell == null) {
            return Decision.no("缺少计时起点");
        }
        // 严格大于：正好 4 小时不升级（"超 4 小时"）
        if (dwell.toMinutes() > ESCALATE_AFTER_HOURS * 60L) {
            return Decision.yes();
        }
        return Decision.no("停留 " + dwell.toMinutes() + " 分钟，未超阈值");
    }

    /**
     * 升级目标角色。
     *
     * <p>文档只说"升级上级"没给具体映射，因此用"当前角色后缀 + _LEAD"的通用规则，
     * 无匹配时升到平台超管 {@code ADMIN}。<b>不猜业务组织结构</b>。</p>
     */
    public static String escalateTargetRole(String currentRoleCode) {
        if (currentRoleCode == null || currentRoleCode.isBlank()) {
            return "ADMIN";
        }
        if ("ADMIN".equals(currentRoleCode)) {
            // 已是最高层，升无可升——保持 ADMIN 并依赖 escalate_to 记录留痕
            return "ADMIN";
        }
        return currentRoleCode + "_LEAD";
    }

    /**
     * 升级动作校验：已升级的节点不允许再次升级。
     *
     * @throws BizException 重复升级
     */
    public static void assertNotEscalated(NodeState node) {
        if (alreadyEscalated(node)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "节点已升级过，不允许重复升级（§15.1 第 3213 行）");
        }
    }
}
