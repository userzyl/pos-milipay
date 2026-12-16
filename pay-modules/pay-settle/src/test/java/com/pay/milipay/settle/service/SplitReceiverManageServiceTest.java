package com.pay.milipay.settle.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.settle.repository.SplitReceiverRepository;
import com.pay.milipay.settle.repository.model.SplitReceiverPO;
import com.pay.milipay.settle.service.impl.SplitReceiverManageServiceImpl;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V105 / §10.2：分账接收方建档/授权/准入——企业门槛、个人实名+人脸+代扣代缴、
 * 三来源上限取最小（授权为空即 0）、授权状态机与协议变更重新授权、证件掩码落库。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SplitReceiverManageServiceTest {

    @Mock private SplitReceiverRepository receiverMapper;

    private SplitReceiverManageServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SplitReceiverManageServiceImpl(receiverMapper);
        when(receiverMapper.selectOne(any())).thenReturn(null);
    }

    private SplitReceiverManageService.CreateCommand person() {
        return new SplitReceiverManageService.CreateCommand("T0001", null, "PERSON", null,
                "张三", null, null, "110101199001011234", "6222021234567890123", true,
                "LABOR", "PLATFORM", 20000000L, 3000, null, null, null, "U1");
    }

    private SplitReceiverManageService.CreateCommand merchant() {
        return new SplitReceiverManageService.CreateCommand("T0001", null, "MERCHANT", "M0001",
                "某某公司", "91110000MA01X", "6222028888888888888", null, null, null,
                null, null, null, 3000, 2000, 2500, "AUTH-1", "U1");
    }

    /** 个人接收方：未人脸核身拒绝；未明确代扣代缴类型拒绝（无法完成代扣不得开通）。 */
    @Test
    void create_person_requires_face_and_tax() {
        SplitReceiverManageService.CreateCommand noFace = person();
        SplitReceiverManageService.CreateCommand cmd = new SplitReceiverManageService.CreateCommand(
                noFace.tenantId(), noFace.receiverNo(), noFace.receiverType(), noFace.merchantNo(),
                noFace.receiverName(), noFace.businessLicenseNo(), noFace.corporateAccountNo(),
                noFace.idCardNo(), noFace.bankCardNo(), false,
                noFace.taxWithholdType(), noFace.taxWithholdBy(), noFace.annualCapFen(),
                noFace.channelCapBp(), noFace.merchantCapBp(), noFace.riskCapBp(),
                noFace.authRef(), noFace.createdBy());
        assertThatThrownBy(() -> service.create(cmd))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("人脸核身");

        assertThatThrownBy(() -> service.create(new SplitReceiverManageService.CreateCommand(
                person().tenantId(), null, "PERSON", null, "张三", null, null,
                "110101199001011234", "6222021234567890123", true,
                null, null, null, 3000, null, null, null, "U1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("代扣代缴");

        verify(receiverMapper, never()).insert(any());
    }

    /** 企业接收方：营业执照+对公+户名必填；三来源上限取最小；证件掩码落库。 */
    @Test
    void create_merchant_gate_and_caps() {
        assertThatThrownBy(() -> service.create(new SplitReceiverManageService.CreateCommand(
                "T0001", null, "MERCHANT", "M0001", "某某公司", null,
                "6222028888888888888", null, null, null, null, null, null,
                3000, null, null, null, "U1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("营业执照");

        SplitReceiverPO po = service.create(merchant());
        assertThat(po.authStatus).isEqualTo("PENDING");
        assertThat(po.effectiveCapBp).isEqualTo(2000);
        assertThat(po.corporateAccountNoMask).isEqualTo("6222****8888");
        verify(receiverMapper).insert(any());
    }

    /** 授权为空即 0：不得用渠道上限兜底。 */
    @Test
    void effectiveCap_merchant_missing_means_zero() {
        assertThat(SplitReceiverManageServiceImpl.effectiveCap(3000, null, null)).isZero();
        assertThat(SplitReceiverManageServiceImpl.effectiveCap(3000, 2000, 2500)).isEqualTo(2000);
        assertThat(SplitReceiverManageServiceImpl.effectiveCap(3000, 2000, 500)).isEqualTo(500);
    }

    /** 授权状态机：PENDING → AUTHORIZED；AUTHORIZED 下换协议 → 回 PENDING 重新授权；REVOKED → 上限归 0。 */
    @Test
    void updateAuth_transitions() {
        SplitReceiverPO saved = service.create(merchant());
        when(receiverMapper.selectOne(any())).thenReturn(saved);

        SplitReceiverPO authorized = service.updateAuth("T0001", saved.receiverNo, "AUTHORIZED", "AUTH-1", "U2");
        assertThat(authorized.authStatus).isEqualTo("AUTHORIZED");
        assertThat(authorized.effectiveCapBp).isEqualTo(2000);

        // 换协议 → 回 PENDING（重新授权）。
        SplitReceiverPO reauth = service.updateAuth("T0001", saved.receiverNo, "AUTHORIZED", "AUTH-2", "U2");
        assertThat(reauth.authStatus).isEqualTo("PENDING");

        // 撤销 → REVOKED + 上限归 0（停用后不得新增分账）。
        reauth.authStatus = "AUTHORIZED";
        SplitReceiverPO revoked = service.updateAuth("T0001", saved.receiverNo, "REVOKED", null, "U2");
        assertThat(revoked.authStatus).isEqualTo("REVOKED");
        assertThat(revoked.effectiveCapBp).isZero();
    }

    /** 列表：tenant 为空时跨租户全量（仅平台端），否则按租户过滤。 */
    @Test
    void list_filters_by_tenant() {
        when(receiverMapper.selectList(any())).thenReturn(List.of());
        service.list("T0001");
        service.list(null);
        verify(receiverMapper, org.mockito.Mockito.times(2)).selectList(any());
    }
}
