package com.pay.milipay.route.controller.dto;

import com.pay.milipay.route.service.SourceAllocationService;

/** 号源额度视图（§4.10.4 第 1090 行三数值）。金额为 long 分。 */
public record SourceQuotaVo(String sourceNo, long totalQuotaFen, int reserveRatioBp,
                            long allocatableFen, long allocatedFen, long remainingFen) {

    public static SourceQuotaVo of(SourceAllocationService.QuotaView view) {
        return new SourceQuotaVo(view.sourceNo(), view.totalQuotaFen(), view.reserveRatioBp(),
                view.allocatableFen(), view.allocatedFen(), view.remainingFen());
    }
}
