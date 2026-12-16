package com.pay.milipay.route.controller.dto;

import com.pay.milipay.route.service.SourceAllocationService;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * P-SP-13 服务商号源分配视图（自家）。
 *
 * <p>只含归属、额度与商户数；<b>不含成本/凭证/路由规则</b>（§4.3、§3.8）。
 * 金额为 long 分。</p>
 */
public record PartnerSourceAllocationVo(
        @JsonProperty("source_no") String sourceNo,
        @JsonProperty("source_name") String sourceName,
        @JsonProperty("channel_code") String channelCode,
        @JsonProperty("status") String status,
        @JsonProperty("allocated_fen") long allocatedFen,
        @JsonProperty("used_fen") long usedFen,
        @JsonProperty("allocated_merchant_count") long allocatedMerchantCount,
        @JsonProperty("remaining_fen") long remainingFen) {

    public static PartnerSourceAllocationVo of(
            SourceAllocationService.PartnerSourceAllocationView view) {
        return new PartnerSourceAllocationVo(view.sourceNo(), view.sourceName(),
                view.channelCode(), view.status(), view.allocatedFen(), view.usedFen(),
                view.allocatedMerchantCount(), view.remainingFen());
    }
}
