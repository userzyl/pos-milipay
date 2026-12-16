package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.ApprovalOrderRepository;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.service.impl.ApprovalGateServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** P1-17：审批单交叉校验——存在 + status=APPROVED + ref_no 匹配，统一拒绝"审批单无效或未通过"。 */
class ApprovalGateServiceImplTest {

    private ApprovalOrderRepository orderMapper;
    private ApprovalGateServiceImpl api;

    @BeforeEach
    void setUp() {
        orderMapper = mock(ApprovalOrderRepository.class);
        api = new ApprovalGateServiceImpl(orderMapper);
    }

    private static ApprovalOrderPO order(String approvalNo, String refNo, String status) {
        ApprovalOrderPO po = new ApprovalOrderPO();
        po.approvalNo = approvalNo;
        po.bizType = "DESTROY";
        po.refNo = refNo;
        po.status = status;
        return po;
    }

    @Test
    void passesWhenApprovalExistsApprovedAndRefMatches() {
        when(orderMapper.selectOne(any())).thenReturn(order("AP1", "SO1", "APPROVED"));

        assertThatCode(() -> api.assertApproved(null, "SO1", "AP1"))
                .doesNotThrowAnyException();
    }

    @Test
    void passesWhenBizTypeAlsoMatches() {
        when(orderMapper.selectOne(any())).thenReturn(order("AP1", "SO1", "APPROVED"));

        assertThatCode(() -> api.assertApproved("DESTROY", "SO1", "AP1"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsForgedApprovalNo() {
        // 伪造单号：表里查不到
        when(orderMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> api.assertApproved(null, "SO1", "AP-FAKE"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
    }

    @Test
    void rejectsBlankApprovalNo() {
        assertThatThrownBy(() -> api.assertApproved(null, "SO1", " "))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
    }

    @Test
    void rejectsApprovalNotApproved() {
        // 他人未走完流程：APPROVING / REJECTED 都不算通过
        when(orderMapper.selectOne(any())).thenReturn(order("AP1", "SO1", "APPROVING"));
        assertThatThrownBy(() -> api.assertApproved(null, "SO1", "AP1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");

        when(orderMapper.selectOne(any())).thenReturn(order("AP1", "SO1", "REJECTED"));
        assertThatThrownBy(() -> api.assertApproved(null, "SO1", "AP1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
    }

    @Test
    void rejectsApprovedButRefNoMismatch() {
        // 他人已通过的审批单，ref_no 绑定的是别的业务单
        when(orderMapper.selectOne(any())).thenReturn(order("AP1", "OTHER-BIZ", "APPROVED"));

        assertThatThrownBy(() -> api.assertApproved(null, "SO1", "AP1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
    }

    @Test
    void rejectsWhenBizRefMissing() {
        when(orderMapper.selectOne(any())).thenReturn(order("AP1", "SO1", "APPROVED"));

        assertThatThrownBy(() -> api.assertApproved(null, null, "AP1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
        assertThatThrownBy(() -> api.assertApproved(null, "", "AP1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
    }

    @Test
    void findPendingByRefReturnsLatestPendingApprovalNo() {
        // 39 号清单遗留 5：DRAFT/APPROVING/APPROVED 视为未决，返回单号供两段式发起复用
        when(orderMapper.selectOne(any())).thenReturn(order("AP2", "SO1", "APPROVING"));

        org.assertj.core.api.Assertions.assertThat(api.findPendingByRef("GUARANTEE", "SO1"))
                .isEqualTo("AP2");
    }

    @Test
    void findPendingByRefIgnoresExecutedAndRejected() {
        // EXECUTED（已执行防重放）与 REJECTED（已驳回）不算未决
        when(orderMapper.selectOne(any())).thenReturn(order("AP1", "SO1", "EXECUTED"));
        org.assertj.core.api.Assertions.assertThat(api.findPendingByRef(null, "SO1")).isNull();

        when(orderMapper.selectOne(any())).thenReturn(order("AP1", "SO1", "REJECTED"));
        org.assertj.core.api.Assertions.assertThat(api.findPendingByRef(null, "SO1")).isNull();
    }

    @Test
    void findPendingByRefBlankRefReturnsNull() {
        org.assertj.core.api.Assertions.assertThat(api.findPendingByRef("GUARANTEE", null))
                .isNull();
        org.assertj.core.api.Assertions.assertThat(api.findPendingByRef("GUARANTEE", " "))
                .isNull();
    }

    @Test
    void rejectsWhenBizTypeMismatch() {
        when(orderMapper.selectOne(any())).thenReturn(order("AP1", "SO1", "APPROVED"));

        assertThatThrownBy(() -> api.assertApproved("GUARANTEE", "SO1", "AP1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批单无效或未通过");
    }
}
