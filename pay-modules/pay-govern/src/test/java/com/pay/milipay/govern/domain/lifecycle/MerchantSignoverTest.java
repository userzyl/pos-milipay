package com.pay.milipay.govern.domain.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * §5.5.9（第 1709–1718 行）商户转签。
 *
 * <p>重点：<b>转签不是迁移</b>——必须换服务商、换号源、换子商户号；
 * 三方确认缺一不可；第 4 条在途归属文档自标"待业务确认"，代码不许替业务拍板。</p>
 */
class MerchantSignoverTest {

    private static List<MerchantSignover.Confirmation> threePartyConfirmed() {
        return List.of(
                new MerchantSignover.Confirmation(MerchantSignover.Party.ORIGIN_SP, true, null),
                new MerchantSignover.Confirmation(MerchantSignover.Party.MERCHANT, true, null),
                new MerchantSignover.Confirmation(MerchantSignover.Party.NEW_SP, true, null));
    }

    private static MerchantSignover.Request valid() {
        return new MerchantSignover.Request("T1", "M1", "SP1", "SP2", "SRC-NEW", "SUB-NEW",
                threePartyConfirmed(), null, false);
    }

    @Test
    void validThreePartySignoverPasses() {
        MerchantSignover.validate(valid());
    }

    @Test
    void newServiceProviderMustDiffer() {
        // 第 1717 行：平台不得原地改归属标识
        MerchantSignover.Request sameSp = new MerchantSignover.Request("T1", "M1", "SP1", "SP1",
                "SRC-NEW", "SUB-NEW", threePartyConfirmed(), null, false);

        assertThatThrownBy(() -> MerchantSignover.validate(sameSp))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不得与原服务商相同");
    }

    @Test
    void mustGenerateNewSourceNo() {
        // 第 1714 行：不得复用原服务商号源
        MerchantSignover.Request noSource = new MerchantSignover.Request("T1", "M1", "SP1", "SP2",
                null, "SUB-NEW", threePartyConfirmed(), null, false);

        assertThatThrownBy(() -> MerchantSignover.validate(noSource))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("新号源号");
    }

    @Test
    void mustGenerateNewSubMerchantNo() {
        // 第 1714 行：不得复用原子商户号
        MerchantSignover.Request noSub = new MerchantSignover.Request("T1", "M1", "SP1", "SP2",
                "SRC-NEW", " ", threePartyConfirmed(), null, false);

        assertThatThrownBy(() -> MerchantSignover.validate(noSub))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("新子商户号");
    }

    @Test
    void allThreePartiesAreRequired() {
        // 第 1713 行：三方书面确认缺一不可
        MerchantSignover.Request onlyTwo = new MerchantSignover.Request("T1", "M1", "SP1", "SP2",
                "SRC-NEW", "SUB-NEW",
                List.of(new MerchantSignover.Confirmation(MerchantSignover.Party.ORIGIN_SP, true, null),
                        new MerchantSignover.Confirmation(MerchantSignover.Party.MERCHANT, true, null)),
                null, false);

        assertThatThrownBy(() -> MerchantSignover.validate(onlyTwo))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("三方书面确认")
                .hasMessageContaining("新服务商");
    }

    @Test
    void rejectionRequiresReason() {
        // 第 1713 行：原服务商拒绝须留理由并进入争议流程
        MerchantSignover.Request noReason = new MerchantSignover.Request("T1", "M1", "SP1", "SP2",
                "SRC-NEW", "SUB-NEW",
                List.of(new MerchantSignover.Confirmation(MerchantSignover.Party.ORIGIN_SP, false, null),
                        new MerchantSignover.Confirmation(MerchantSignover.Party.MERCHANT, true, null),
                        new MerchantSignover.Confirmation(MerchantSignover.Party.NEW_SP, true, null)),
                null, false);

        assertThatThrownBy(() -> MerchantSignover.validate(noReason))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("拒绝转签必须填写理由");
    }

    @Test
    void rejectionWithReasonIsAccepted() {
        // 拒绝留理由时错误信息应指向"缺确认"，而不是"缺理由"——
        // 拒绝本身是合法业务结果，进争议流程由上游处理
        MerchantSignover.Request rejected = new MerchantSignover.Request("T1", "M1", "SP1", "SP2",
                "SRC-NEW", "SUB-NEW",
                List.of(new MerchantSignover.Confirmation(MerchantSignover.Party.ORIGIN_SP, false,
                                "客户欠款未清"),
                        new MerchantSignover.Confirmation(MerchantSignover.Party.MERCHANT, true, null),
                        new MerchantSignover.Confirmation(MerchantSignover.Party.NEW_SP, true, null)),
                null, false);

        assertThatThrownBy(() -> MerchantSignover.validate(rejected))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("三方书面确认")
                .hasMessageContaining("原服务商");
        assertThat(rejected.confirmations().get(0).rejectNote()).isEqualTo("客户欠款未清");
    }

    @Test
    void forcedSignoverSkipsThreePartyConfirmation() {
        // 第 1718 行：原主体注销/失联可强制转签
        MerchantSignover.Request forced = new MerchantSignover.Request("T1", "M1", "SP1", "SP2",
                "SRC-NEW", "SUB-NEW", null, null, true);

        MerchantSignover.validate(forced);
    }

    @Test
    void inFlightOwnerNoteCarriesPendingConfirmFlag() {
        // 第 1716 行：在途归属"待业务确认"——备注必须能看出这个约定来自哪一条
        String note = MerchantSignover.inFlightOwnerNote(null);

        assertThat(note).contains("§5.5.9 第4条").contains("待业务确认");
    }

    @Test
    void inFlightOwnerNoteKeepsAgreedOwner() {
        String note = MerchantSignover.inFlightOwnerNote("原服务商继续履约");

        assertThat(note).startsWith("原服务商继续履约").contains("待业务确认");
    }

    @Test
    void serviceProviderClearanceBlockedWhileMerchantUnfinished() {
        // 第 1717 行：转签完成前原服务商不得被清退
        assertThatThrownBy(() -> MerchantSignover.assertServiceProviderClearanceAllowed(false, true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("必须完成全部商户转签承接或注销");
    }

    @Test
    void serviceProviderClearanceAllowedWhenAllDone() {
        MerchantSignover.assertServiceProviderClearanceAllowed(true, true);
        MerchantSignover.assertServiceProviderClearanceAllowed(false, false);
    }

    @Test
    void forceAllowedOnlyWhenOriginDeregisteredOrUnreachable() {
        assertThat(MerchantSignover.forceAllowed(true, false)).isTrue();
        assertThat(MerchantSignover.forceAllowed(false, true)).isTrue();
        assertThat(MerchantSignover.forceAllowed(false, false)).isFalse();
    }
}
