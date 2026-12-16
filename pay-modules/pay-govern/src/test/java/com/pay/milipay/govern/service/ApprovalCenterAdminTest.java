package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.ApprovalNodeRepository;
import com.pay.milipay.govern.repository.ApprovalOrderRepository;
import com.pay.milipay.govern.repository.model.ApprovalNodePO;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.service.impl.ApprovalServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * S09 审批中心补齐：创建审批单（标题/内容/节点角色）与 decide 互斥校验——
 * 发起人≠审批人、同角色组串行节点不得同一账号（§15.1）。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ApprovalCenterAdminTest {

    @Mock private ApprovalOrderRepository orderMapper;
    @Mock private ApprovalNodeRepository nodeMapper;

    private ApprovalService service() {
        return new ApprovalServiceImpl(orderMapper, nodeMapper);
    }

    private ApprovalOrderPO order(String status, int current, String submitter) {
        ApprovalOrderPO o = new ApprovalOrderPO();
        o.approvalNo = "AP1";
        o.status = status;
        o.currentNode = current;
        o.submitter = submitter;
        return o;
    }

    private ApprovalNodePO node(int seq, String roleCode, String approver) {
        ApprovalNodePO n = new ApprovalNodePO();
        n.nodeNo = "AN" + seq;
        n.approvalNo = "AP1";
        n.seq = seq;
        n.roleCode = roleCode;
        n.approver = approver;
        return n;
    }

    @Test
    void create_writes_title_content_and_serial_role_nodes() {
        when(orderMapper.insert(any())).thenReturn(1);
        when(nodeMapper.insert(any())).thenReturn(1);

        ApprovalOrderPO created = service().create(new ApprovalService.CreateCommand(
                "DEPOSIT_REFUND", "DN1", "T1", 100L, "U1",
                List.of("FINANCE", "ADMIN"), "保证金退还", "商户 T1 申请退还保证金 1.00 元"));

        assertThat(created.status).isEqualTo("DRAFT");
        assertThat(created.submitter).isEqualTo("U1");
        assertThat(created.title).isEqualTo("保证金退还");
        assertThat(created.content).contains("T1");

        ArgumentCaptor<ApprovalNodePO> nodes = ArgumentCaptor.forClass(ApprovalNodePO.class);
        org.mockito.Mockito.verify(nodeMapper, org.mockito.Mockito.times(2)).insert(nodes.capture());
        assertThat(nodes.getAllValues().stream().map(n -> n.roleCode).toList())
                .containsExactly("FINANCE", "ADMIN");
        assertThat(nodes.getAllValues().stream().map(n -> n.seq).toList())
                .containsExactly(1, 2);
    }

    @Test
    void create_requires_biz_type_ref_no_submitter_and_roles() {
        assertThatThrownBy(() -> service().create(new ApprovalService.CreateCommand(
                null, "DN1", "T1", null, "U1", List.of("FINANCE"), null, null)))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service().create(new ApprovalService.CreateCommand(
                "DEPOSIT_REFUND", "DN1", "T1", null, "U1", List.of(), null, null)))
                .isInstanceOf(BizException.class);
    }

    @Test
    void submitter_cannot_decide_own_order() {
        // 发起人 U1 亲自审批自己的单据 → 拒绝
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 1, "U1"));
        when(nodeMapper.selectOne(any())).thenReturn(node(1, "FINANCE", null));

        assertThatThrownBy(() -> service().decide("AP1", "U1", List.of("FINANCE"), "APPROVE", "ok"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("发起人不得审批");
    }

    @Test
    void same_role_serial_nodes_reject_same_approver() {
        // 两个 FINANCE 串行节点：第 1 节点已被 U2 审批，第 2 节点不得再由 U2 审批
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 2, "U1"));
        // 第一次 selectOne 取当前节点（seq=2），第二次取上一节点（seq=1）
        when(nodeMapper.selectOne(any())).thenReturn(node(2, "FINANCE", null),
                node(1, "FINANCE", "U2"));
        when(nodeMapper.selectList(any())).thenReturn(List.of(
                node(1, "FINANCE", "U2"), node(2, "FINANCE", null)));

        assertThatThrownBy(() -> service().decide("AP1", "U2", List.of("FINANCE"), "APPROVE", "ok"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("同一账号连续审批");
    }

    @Test
    void different_approver_on_same_role_node_passes_and_advances() {
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 2, "U1"));
        ApprovalNodePO current = node(2, "FINANCE", null);
        when(nodeMapper.selectOne(any())).thenReturn(current, node(1, "FINANCE", "U2"));
        when(nodeMapper.selectList(any())).thenReturn(List.of(
                node(1, "FINANCE", "U2"), node(2, "FINANCE", null)));

        ApprovalOrderPO done = service().decide("AP1", "U3", List.of("FINANCE"), "APPROVE", "ok");

        assertThat(done.status).isEqualTo("APPROVED");
        assertThat(current.decidedAt).isNotNull();
    }

    @Test
    void different_role_previous_node_does_not_trigger_mutual_exclusion() {
        // 上一节点角色不同（ADMIN），即使审批人同名也不属于同角色组互斥
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 2, "U1"));
        ApprovalNodePO current = node(2, "FINANCE", null);
        when(nodeMapper.selectOne(any())).thenReturn(current, node(1, "ADMIN", "U3"));
        when(nodeMapper.selectList(any())).thenReturn(List.of(
                node(1, "ADMIN", "U3"), node(2, "FINANCE", null)));

        ApprovalOrderPO done = service().decide("AP1", "U3", List.of("FINANCE"), "APPROVE", "ok");

        assertThat(done.status).isEqualTo("APPROVED");
    }

    @Test
    void submittable_then_decide_records_time() {
        ApprovalOrderPO draft = order("DRAFT", 0, "U1");
        when(orderMapper.selectOne(any())).thenReturn(draft);

        ApprovalOrderPO approving = service().submit("AP1");

        assertThat(approving.status).isEqualTo("APPROVING");
        assertThat(approving.submittedAt).isBeforeOrEqualTo(LocalDateTime.now().plusSeconds(1));
    }
}
