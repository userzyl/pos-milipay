package com.pay.milipay.govern.service;

import com.pay.milipay.govern.domain.release.ApprovalEscalation;
import java.time.LocalDateTime;
import java.util.List;

/**
 * §15.1（第 3213 行）审批节点停留超 4 小时自动升级上级。
 *
 * <p>粒度是<b>节点</b>不是单据，原因见 {@link ApprovalEscalation}。</p>
 */
public interface ApprovalEscalationService {

    /** 一次扫描的结果。 */
    record ScanResult(int scanned, int escalated, List<String> skippedReasons) {

        public static ScanResult empty() {
            return new ScanResult(0, 0, List.of());
        }
    }

    /**
     * 扫描并升级超时节点。
     *
     * @param now 当前时刻（注入便于测试）
     * @return 扫描统计
     */
    ScanResult scan(LocalDateTime now);

    /** 判定单个节点是否需要升级（不落库，供详情页展示倒计时）。 */
    ApprovalEscalation.Decision evaluate(ApprovalEscalation.NodeState node, LocalDateTime now);
}
