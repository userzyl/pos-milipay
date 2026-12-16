package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import com.pay.milipay.govern.service.impl.EntitlementServiceImpl;

import com.pay.milipay.govern.service.impl.ConfigServiceImpl;

import com.pay.milipay.govern.service.impl.ApprovalServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.model.ApprovalNodePO;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.repository.model.ConfigItemPO;
import com.pay.milipay.govern.repository.model.ConfigVersionPO;
import com.pay.milipay.govern.repository.model.SaasEntitlementPO;
import com.pay.milipay.govern.repository.ApprovalNodeRepository;
import com.pay.milipay.govern.repository.ApprovalOrderRepository;
import com.pay.milipay.govern.repository.ConfigItemRepository;
import com.pay.milipay.govern.repository.ConfigVersionRepository;
import com.pay.milipay.govern.repository.SaasEntitlementRepository;
import com.pay.milipay.govern.service.ApprovalService;
import com.pay.milipay.govern.service.ConfigService;
import com.pay.milipay.govern.service.EntitlementService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GovernCoreTest {

    @Mock private ApprovalOrderRepository orderMapper;
    @Mock private ApprovalNodeRepository nodeMapper;
    @Mock private ConfigItemRepository itemMapper;
    @Mock private ConfigVersionRepository versionMapper;
    @Mock private SaasEntitlementRepository entitlementMapper;

    private ApprovalService approval() {
        return new ApprovalServiceImpl(orderMapper, nodeMapper);
    }

    private ApprovalOrderPO order(String status, int current) {
        ApprovalOrderPO o = new ApprovalOrderPO();
        o.approvalNo = "AP1";
        o.status = status;
        o.currentNode = current;
        o.submitter = "U1";
        return o;
    }

    private ApprovalNodePO node(int seq) {
        ApprovalNodePO n = new ApprovalNodePO();
        n.nodeNo = "AN" + seq;
        n.approvalNo = "AP1";
        n.seq = seq;
        n.roleCode = "FINANCE";
        return n;
    }

    @Test
    void serial_approval_advances_then_approves() {
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 1));
        when(nodeMapper.selectOne(any())).thenReturn(node(1));
        when(nodeMapper.selectList(any())).thenReturn(List.of(node(1), node(2)));

        ApprovalOrderPO afterFirst = approval().decide("AP1", "U2", List.of("FINANCE"), "APPROVE", "ok");

        assertThat(afterFirst.currentNode).isEqualTo(2);
    }

    @Test
    void last_node_approval_finishes_order() {
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 2));
        when(nodeMapper.selectOne(any())).thenReturn(node(2));
        when(nodeMapper.selectList(any())).thenReturn(List.of(node(1), node(2)));

        ApprovalOrderPO done = approval().decide("AP1", "U3", List.of("FINANCE"), "APPROVE", "ok");

        assertThat(done.status).isEqualTo("APPROVED");
    }

    @Test
    void rejection_with_comment_finishes_order() {
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 1));
        when(nodeMapper.selectOne(any())).thenReturn(node(1));

        ApprovalOrderPO rejected = approval().decide(
                "AP1", "U2", List.of("FINANCE"), "REJECT", "资料不全");

        assertThat(rejected.status).isEqualTo("REJECTED");
        assertThat(rejected.finishedAt).isNotNull();
        assertThat(nodeMapper.selectOne(any()).decision).isEqualTo("REJECT");
    }

    @Test
    void rejection_requires_comment() {
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 1));
        when(nodeMapper.selectOne(any())).thenReturn(node(1));

        assertThatThrownBy(() -> approval().decide("AP1", "U2", List.of("FINANCE"), "REJECT", " "))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("意见");
    }

    @Test
    void approver_role_must_match_node_role() {
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 1));
        when(nodeMapper.selectOne(any())).thenReturn(node(1));

        assertThatThrownBy(() -> approval().decide("AP1", "U2", List.of("ADMIN"), "APPROVE", "ok"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300001"));
    }

    @Test
    void decide_on_non_approving_order_is_state_conflict() {
        when(orderMapper.selectOne(any())).thenReturn(order("DRAFT", 0));

        assertThatThrownBy(() -> approval().decide("AP1", "U2", List.of("FINANCE"), "APPROVE", "ok"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10500002"));
    }

    @Test
    void illegal_decision_value_is_parameter_error() {
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 1));
        when(nodeMapper.selectOne(any())).thenReturn(node(1));

        assertThatThrownBy(() -> approval().decide("AP1", "U2", List.of("FINANCE"), "HOLD", "x"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
    }

    @Test
    void config_rollback_restores_before_value_and_marks_version() {
        ConfigService service = new ConfigServiceImpl(itemMapper, versionMapper);
        ConfigVersionPO version = new ConfigVersionPO();
        version.id = 9L;
        version.configKey = "pay.timeout";
        version.beforeJson = "10";
        version.rolledBack = 0;
        ConfigItemPO item = new ConfigItemPO();
        item.configKey = "pay.timeout";
        item.configValue = "20";
        item.version = 2;
        when(versionMapper.selectById(9L)).thenReturn(version);
        when(itemMapper.selectOne(any())).thenReturn(item);

        ConfigItemPO rolled = service.rollback("pay.timeout", "ENV", "", 9L);

        assertThat(rolled.configValue).isEqualTo("10");
        assertThat(version.rolledBack).isEqualTo(1);
        verify(itemMapper).updateById(item);
    }

    @Test
    void disabled_entitlement_is_rejected() {
        SaasEntitlementPO po = new SaasEntitlementPO();
        po.enabled = 0;
        po.effectiveFrom = LocalDateTime.now().minusDays(1);
        when(entitlementMapper.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> new EntitlementServiceImpl(entitlementMapper)
                .require("T1", "channel.spi"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("能力未开通");
    }

    @Test
    void entitlement_quota_exceeded_is_rejected() {
        SaasEntitlementPO po = new SaasEntitlementPO();
        po.enabled = 1;
        po.effectiveFrom = LocalDateTime.now().minusDays(1);
        po.quotaLimit = 10L;
        po.quotaUsed = 9L;
        when(entitlementMapper.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> new EntitlementServiceImpl(entitlementMapper)
                .consume("T1", "channel.spi", 2))
                .isInstanceOf(BizException.class);
    }
}
