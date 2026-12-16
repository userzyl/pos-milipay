package com.pay.milipay.adapters.wxpay;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** P-D3 / W18：微信进件状态八值到平台九态的映射与开通判定。 */
class WxApplymentStateMapperTest {

    @Test
    void mapsOfficialStates() {
        assertThat(WxApplymentStateMapper.toReportStatus("APPLYMENT_STATE_AUDITING"))
                .isEqualTo("AUDITING");
        assertThat(WxApplymentStateMapper.toReportStatus("APPLYMENT_STATE_REJECTED"))
                .isEqualTo("REJECTED");
        assertThat(WxApplymentStateMapper.toReportStatus("APPLYMENT_STATE_TO_BE_SIGNED"))
                .isEqualTo("NEED_SIGN");
        assertThat(WxApplymentStateMapper.toReportStatus("APPLYMENT_STATE_SIGNING"))
                .isEqualTo("NEED_SIGN");
        assertThat(WxApplymentStateMapper.toReportStatus("APPLYMENT_STATE_FINISHED"))
                .isEqualTo("ACTIVE");
    }

    @Test
    void onlyFinishedWithSubMchidIsOpen() {
        assertThat(WxApplymentStateMapper.finished("APPLYMENT_STATE_FINISHED", "1900000109"))
                .isTrue();
        assertThat(WxApplymentStateMapper.finished("APPLYMENT_STATE_FINISHED", null)).isFalse();
        assertThat(WxApplymentStateMapper.finished("APPLYMENT_STATE_TO_BE_SIGNED", "1900000109"))
                .isFalse();
    }

    @Test
    void mapsV3OfficialStates() {
        assertThat(WxApplymentStateMapper.toReportStatus("CHECKING"))
                .isEqualTo("CHECKING");
        assertThat(WxApplymentStateMapper.toReportStatus("ACCOUNT_NEED_VERIFY"))
                .isEqualTo("ACCOUNT_NEED_VERIFY");
        assertThat(WxApplymentStateMapper.toReportStatus("FINISH"))
                .isEqualTo("ACTIVE");
        assertThat(WxApplymentStateMapper.toReportStatus("FROZEN"))
                .isEqualTo("FROZEN");
        assertThat(WxApplymentStateMapper.finished("FINISH", "1900000109")).isTrue();
        assertThat(WxApplymentStateMapper.unknown("FINISH")).isFalse();
    }

    @Test
    void unknownStateStaysNotOpen() {
        assertThat(WxApplymentStateMapper.unknown("APPLYMENT_STATE_NEW")).isTrue();
        assertThat(WxApplymentStateMapper.toReportStatus("APPLYMENT_STATE_NEW"))
                .isEqualTo("APPLYMENT_STATE_NEW");
        assertThat(WxApplymentStateMapper.notOpen("APPLYMENT_STATE_NEW")).isTrue();
    }
}
