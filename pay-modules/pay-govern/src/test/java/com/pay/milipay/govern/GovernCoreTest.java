package com.pay.milipay.govern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.entity.ApprovalNodePO;
import com.pay.milipay.govern.entity.ApprovalOrderPO;
import com.pay.milipay.govern.entity.ConfigItemPO;
import com.pay.milipay.govern.entity.ConfigVersionPO;
import com.pay.milipay.govern.entity.SaasEntitlementPO;
import com.pay.milipay.govern.mapper.ApprovalNodeMapper;
import com.pay.milipay.govern.mapper.ApprovalOrderMapper;
import com.pay.milipay.govern.mapper.ConfigItemMapper;
import com.pay.milipay.govern.mapper.ConfigVersionMapper;
import com.pay.milipay.govern.mapper.SaasEntitlementMapper;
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

    @Mock private ApprovalOrderMapper orderMapper;
    @Mock private ApprovalNodeMapper nodeMapper;
    @Mock private ConfigItemMapper itemMapper;
    @Mock private ConfigVersionMapper versionMapper;
    @Mock private SaasEntitlementMapper entitlementMapper;

    private ApprovalService approval() {
        return new ApprovalService(orderMapper, nodeMapper);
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

        ApprovalOrderPO afterFirst = approval().decide("AP1", "U2", "APPROVE", "ok");

        assertThat(afterFirst.currentNode).isEqualTo(2);
    }

    @Test
    void last_node_approval_finishes_order() {
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 2));
        when(nodeMapper.selectOne(any())).thenReturn(node(2));
        when(nodeMapper.selectList(any())).thenReturn(List.of(node(1), node(2)));

        ApprovalOrderPO done = approval().decide("AP1", "U3", "APPROVE", "ok");

        assertThat(done.status).isEqualTo("APPROVED");
    }

    @Test
    void rejection_requires_comment() {
        when(orderMapper.selectOne(any())).thenReturn(order("APPROVING", 1));
        when(nodeMapper.selectOne(any())).thenReturn(node(1));

        assertThatThrownBy(() -> approval().decide("AP1", "U2", "REJECT", " "))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("意见");
    }

    @Test
    void config_rollback_restores_before_value_and_marks_version() {
        ConfigService service = new ConfigService(itemMapper, versionMapper);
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

        assertThatThrownBy(() -> new EntitlementService(entitlementMapper)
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

        assertThatThrownBy(() -> new EntitlementService(entitlementMapper)
                .consume("T1", "channel.spi", 2))
                .isInstanceOf(BizException.class);
    }
}
