package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.contracts.dict.BillStatusDisplay;
import org.junit.jupiter.api.Test;

/** S10：公共分页上限 200 与展示状态映射。 */
class BillStatusDisplayTest {

    @Test
    void pageSizeCapsAtTwoHundred() {
        assertThat(PageResult.MAX_PAGE_SIZE).isEqualTo(200);
        assertThat(PageResult.normalizePageSize(0)).isEqualTo(PageResult.DEFAULT_PAGE_SIZE);
        assertThat(PageResult.normalizePageSize(500)).isEqualTo(200);
        assertThat(PageResult.normalizePage(0)).isEqualTo(1);
    }

    @Test
    void paymentUnknownChannelStatusShowsUnknown() {
        assertThat(BillStatusDisplay.payment("PAYING", "UNKNOWN").label()).isEqualTo("未知");
        assertThat(BillStatusDisplay.payment("PAYING", "SUCCESS").label()).isEqualTo("处理中");
        assertThat(BillStatusDisplay.payment("CLOSED", null).label()).isEqualTo("已关闭");
    }

    @Test
    void refundManualRequiredWins() {
        assertThat(BillStatusDisplay.refund("SUCCESS", true).group()).isEqualTo("MANUAL");
        assertThat(BillStatusDisplay.refund("SUCCESS", false).group()).isEqualTo("SUCCESS");
    }

    @Test
    void splitReversePendingIsNotSuccess() {
        assertThat(BillStatusDisplay.distributionDisplay("SUCCESS", true, "UNKNOWN").label())
                .isEqualTo("回退中");
        assertThat(BillStatusDisplay.distributionDisplay("SUCCESS", true, "FAILED").label())
                .isEqualTo("回退失败");
        assertThat(BillStatusDisplay.distributionDisplay("SUCCESS", false, null).label()).isEqualTo("成功");
    }

    @Test
    void legacyBalanceIsFrozenForManual() {
        assertThat(BillStatusDisplay.profit("PENDING", "BALANCE").group())
                .isEqualTo("MANUAL");
        assertThat(BillStatusDisplay.profit("PENDING", "BANK").label()).isEqualTo("待发放");
    }

    @Test
    void adjustStatusMapping() {
        assertThat(BillStatusDisplay.adjust("PENDING").label()).isEqualTo("待复核");
        assertThat(BillStatusDisplay.adjust("EXECUTED").group()).isEqualTo("SUCCESS");
    }

    @Test
    void payoutReturnedShowsReturnTicket() {
        assertThat(BillStatusDisplay.payout("FAILED", "RETURNED").label()).isEqualTo("退票");
        assertThat(BillStatusDisplay.payout("DRAFT", null).label()).isEqualTo("待复核");
    }

    /** P1-16：退票且转人工时展示"退票·待人工处理"（MANUAL 组），不新增状态值。 */
    @Test
    void payoutReturnedManualRequiredShowsManualGroup() {
        assertThat(BillStatusDisplay.payout("REJECTED", "RETURNED", true).label())
                .isEqualTo("退票·待人工处理");
        assertThat(BillStatusDisplay.payout("REJECTED", "RETURNED", true).group())
                .isEqualTo("MANUAL");
        assertThat(BillStatusDisplay.payout("REJECTED", "RETURNED", false).label())
                .isEqualTo("退票");
        assertThat(BillStatusDisplay.payout("REJECTED", null, true).label()).isEqualTo("失败");
    }

    @Test
    void applymentOnlyActiveIsSuccess() {
        assertThat(BillStatusDisplay.applyment("NEED_SIGN").group()).isEqualTo("PROCESSING");
        assertThat(BillStatusDisplay.applyment("ACTIVE").group()).isEqualTo("SUCCESS");
        assertThat(BillStatusDisplay.applyment("REJECTED").group()).isEqualTo("FAILED");
    }
}
