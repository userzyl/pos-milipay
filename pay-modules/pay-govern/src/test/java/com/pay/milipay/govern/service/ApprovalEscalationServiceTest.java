package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.ApprovalNodeRepository;
import com.pay.milipay.govern.repository.ApprovalOrderRepository;
import com.pay.milipay.govern.repository.RouteGrayReleaseRepository;
import com.pay.milipay.govern.repository.model.ApprovalNodePO;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.repository.model.RouteGrayReleasePO;
import com.pay.milipay.govern.service.impl.ApprovalEscalationServiceImpl;
import com.pay.milipay.govern.service.impl.RouteGrayServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * B-25 接线后的行为测试：规则已在 ApprovalEscalationTest / RouteGrayReleaseTest 覆盖，
 * 这里验"取数 + 落库 + 入口"是否正确，尤其是节点级粒度与回退约束。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ApprovalEscalationServiceTest {

    @Mock private ApprovalOrderRepository orderRepository;
    @Mock private ApprovalNodeRepository nodeRepository;
    @Mock private RouteGrayReleaseRepository grayRepository;

    private ApprovalEscalationServiceImpl escalation() {
        return new ApprovalEscalationServiceImpl(orderRepository, nodeRepository);
    }

    private RouteGrayServiceImpl gray() {
        return new RouteGrayServiceImpl(grayRepository);
    }

    private static ApprovalOrderPO order(String no, String status) {
        ApprovalOrderPO po = new ApprovalOrderPO();
        po.approvalNo = no;
        po.status = status;
        return po;
    }

    private static ApprovalNodePO node(String no, String approvalNo, int seq, String role,
                                       LocalDateTime enteredAt, LocalDateTime decidedAt) {
        ApprovalNodePO po = new ApprovalNodePO();
        po.nodeNo = no;
        po.approvalNo = approvalNo;
        po.seq = seq;
        po.roleCode = role;
        po.enteredAt = enteredAt;
        po.createdAt = enteredAt;
        po.decidedAt = decidedAt;
        return po;
    }

    @Test
    void onlyApprovingOrdersAreScanned() {
        when(orderRepository.selectList(any())).thenReturn(List.of());

        ApprovalEscalationService.ScanResult result = escalation().scan(LocalDateTime.now());

        assertThat(result.scanned()).isZero();
        assertThat(result.escalated()).isZero();
    }

    @Test
    void overtimeNodeIsEscalatedToLeadRole() {
        when(orderRepository.selectList(any())).thenReturn(List.of(order("AP1", "APPROVING")));
        ApprovalNodePO overtime = node("AN1", "AP1", 1, "RISK",
                LocalDateTime.now().minusHours(5), null);
        when(nodeRepository.selectList(any())).thenReturn(List.of(overtime));

        ApprovalEscalationService.ScanResult result = escalation().scan(LocalDateTime.now());

        assertThat(result.escalated()).isEqualTo(1);
        assertThat(overtime.escalatedAt).isNotNull();
        assertThat(overtime.escalateTo).isEqualTo("RISK_LEAD");
        assertThat(overtime.roleCode).isEqualTo("RISK_LEAD");
    }

    @Test
    void justEnteredSecondNodeIsNotEscalatedEvenIfOrderIsOld() {
        // 单据 6 小时前创建，但第 2 节点 30 分钟前才进入 → 不升级（节点级粒度）
        when(orderRepository.selectList(any())).thenReturn(List.of(order("AP1", "APPROVING")));
        ApprovalNodePO second = node("AN2", "AP1", 2, "FINANCE",
                LocalDateTime.now().minusMinutes(30), null);
        when(nodeRepository.selectList(any())).thenReturn(List.of(second));

        ApprovalEscalationService.ScanResult result = escalation().scan(LocalDateTime.now());

        assertThat(result.escalated()).isZero();
        assertThat(second.escalatedAt).isNull();
    }

    @Test
    void alreadyEscalatedNodeIsSkipped() {
        when(orderRepository.selectList(any())).thenReturn(List.of(order("AP1", "APPROVING")));
        ApprovalNodePO done = node("AN1", "AP1", 1, "RISK_LEAD",
                LocalDateTime.now().minusHours(10), null);
        done.escalatedAt = LocalDateTime.now().minusHours(5);
        when(nodeRepository.selectList(any())).thenReturn(List.of(done));

        assertThat(escalation().scan(LocalDateTime.now()).escalated()).isZero();
    }

    @Test
    void decidedNodeIsSkipped() {
        when(orderRepository.selectList(any())).thenReturn(List.of(order("AP1", "APPROVING")));
        ApprovalNodePO decided = node("AN1", "AP1", 1, "RISK",
                LocalDateTime.now().minusHours(10), LocalDateTime.now().minusHours(9));
        when(nodeRepository.selectList(any())).thenReturn(List.of(decided));

        assertThat(escalation().scan(LocalDateTime.now()).escalated()).isZero();
    }

    // ---------- 灰度 ----------

    private RouteGrayReleasePO gray(String releaseNo, String status, int stageBp) {
        RouteGrayReleasePO po = new RouteGrayReleasePO();
        po.releaseNo = releaseNo;
        po.ruleCode = "R1";
        po.stageBp = stageBp;
        po.status = status;
        po.previousReleaseNo = "GR0";
        return po;
    }

    @Test
    void startRequiresRollbackTarget() {
        assertThatThrownBy(() -> gray().start("R1", "SP1", null, "op"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("回退目标");
    }

    @Test
    void startBeginsAtFirstStage() {
        RouteGrayService.GrayView view = gray().start("R1", "SP1", "GR0", "op");

        assertThat(view.stageBp()).isEqualTo(100);
        assertThat(view.status()).isEqualTo("RUNNING");
        assertThat(view.rollbackReady()).isTrue();
    }

    @Test
    void promoteWalksStageByStage() {
        RouteGrayReleasePO po = gray("GR1", "RUNNING", 100);
        when(grayRepository.selectOne(any())).thenReturn(po);

        assertThat(gray().promote("GR1", 1000, "op").stageBp()).isEqualTo(1000);
    }

    @Test
    void promoteCannotSkipStage() {
        RouteGrayReleasePO po = gray("GR1", "RUNNING", 100);
        when(grayRepository.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> gray().promote("GR1", 5000, "op"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("逐档推进");
    }

    @Test
    void rollbackAllowedWhileRunning() {
        RouteGrayReleasePO po = gray("GR1", "RUNNING", 5000);
        when(grayRepository.selectOne(any())).thenReturn(po);

        RouteGrayService.GrayView view = gray().rollback("GR1", "指标异常", "op");

        assertThat(view.status()).isEqualTo("ROLLED_BACK");
        assertThat(view.rolledBackAt()).isNotNull();
        assertThat(view.rollbackReason()).isEqualTo("指标异常");
    }

    @Test
    void rollbackAllowedAfterCompleted() {
        RouteGrayReleasePO po = gray("GR1", "COMPLETED", 10000);
        when(grayRepository.selectOne(any())).thenReturn(po);

        assertThat(gray().rollback("GR1", "回退", "op").status()).isEqualTo("ROLLED_BACK");
    }

    @Test
    void rolledBackCannotPromoteAgain() {
        RouteGrayReleasePO po = gray("GR1", "ROLLED_BACK", 1000);
        when(grayRepository.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> gray().promote("GR1", 5000, "op"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("重新发起灰度");
    }

    @Test
    void missingReleaseReportsNotFound() {
        when(grayRepository.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> gray().detail("GRX"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不存在");
    }

    @Test
    void illegalStoredStatusIsRejectedNotGuessed() {
        RouteGrayReleasePO po = gray("GR1", "WEIRD", 100);
        when(grayRepository.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> gray().promote("GR1", 1000, "op"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("灰度状态非法");
    }
}
