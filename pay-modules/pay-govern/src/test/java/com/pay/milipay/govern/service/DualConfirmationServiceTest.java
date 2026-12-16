package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.mapper.DualConfirmationMapper;
import com.pay.milipay.govern.repository.model.DualConfirmationPO;
import com.pay.milipay.govern.service.impl.DualConfirmationServiceImpl;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** M07：发起/确认必须是不同账号与会话；确认单绑定场景与业务键且 10 分钟过期。 */
class DualConfirmationServiceTest {

    private DualConfirmationPO pending() {
        DualConfirmationPO po = new DualConfirmationPO();
        po.id = 1L;
        po.scene = "JOB_EXECUTE";
        po.bizKey = "JOB_EXECUTE:T-22:2026121010";
        po.initiator = "A";
        po.initiatorSession = "S1";
        po.status = "PENDING";
        po.expireAt = LocalDateTime.now().plusMinutes(5);
        return po;
    }

    @Test
    void initiateInsertPendingRecord() {
        DualConfirmationMapper mapper = mock(DualConfirmationMapper.class);
        new DualConfirmationServiceImpl(mapper)
                .initiate("JOB_EXECUTE", "JOB_EXECUTE:T-22:2026121010", "A", "执行 T-22");
        verify(mapper).insert(any(DualConfirmationPO.class));
    }

    @Test
    void sameAccountCannotConfirm() {
        DualConfirmationMapper mapper = mock(DualConfirmationMapper.class);
        when(mapper.selectById(1L)).thenReturn(pending());
        assertThatThrownBy(() -> new DualConfirmationServiceImpl(mapper)
                .decide(1L, "A", "S2", true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("发起人相同");
    }

    @Test
    void sameSessionCannotConfirm() {
        DualConfirmationMapper mapper = mock(DualConfirmationMapper.class);
        when(mapper.selectById(1L)).thenReturn(pending());
        assertThatThrownBy(() -> new DualConfirmationServiceImpl(mapper)
                .decide(1L, "B", "S1", true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("会话");
    }

    @Test
    void approvedRecordCanBeAssertedButNotByConfirmer() {
        DualConfirmationMapper mapper = mock(DualConfirmationMapper.class);
        DualConfirmationPO po = pending();
        po.status = "APPROVED";
        po.confirmer = "B";
        when(mapper.selectById(1L)).thenReturn(po);
        DualConfirmationServiceImpl service = new DualConfirmationServiceImpl(mapper);

        service.assertConfirmed("JOB_EXECUTE", po.bizKey, 1L, "C");
        assertThatThrownBy(() -> service.assertConfirmed("JOB_EXECUTE", po.bizKey, 1L, "B"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("确认人与操作人");
    }

    @Test
    void missingConfirmationOrWrongBizKeyIsRejected() {
        DualConfirmationMapper mapper = mock(DualConfirmationMapper.class);
        DualConfirmationPO po = pending();
        po.status = "APPROVED";
        when(mapper.selectById(1L)).thenReturn(po);
        DualConfirmationServiceImpl service = new DualConfirmationServiceImpl(mapper);

        assertThatThrownBy(() -> service.assertConfirmed("JOB_EXECUTE", po.bizKey, null, "C"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service.assertConfirmed("JOB_EXECUTE", "OTHER", 1L, "C"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不匹配");
    }

    @Test
    void expiredPendingIsRejected() {
        DualConfirmationMapper mapper = mock(DualConfirmationMapper.class);
        DualConfirmationPO po = pending();
        po.expireAt = LocalDateTime.now().minusSeconds(1);
        when(mapper.selectById(1L)).thenReturn(po);

        assertThatThrownBy(() -> new DualConfirmationServiceImpl(mapper)
                .assertConfirmed("JOB_EXECUTE", po.bizKey, 1L, "C"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("过期");
    }
}
