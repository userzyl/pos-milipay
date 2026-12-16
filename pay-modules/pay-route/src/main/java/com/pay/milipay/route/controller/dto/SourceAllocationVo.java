package com.pay.milipay.route.controller.dto;

import com.pay.milipay.route.service.SourceAllocationService;

/** 号源分配视图（§4.10.4）。金额为 long 分。 */
public record SourceAllocationVo(String sourceNo, String mchNo, String tenantId, String scene,
                                 long allocatedFen, long usedFen, String status,
                                 String grantedBy, String grantedAt, String revokedAt,
                                 String revokeReason, String reuseHint) {

    public static SourceAllocationVo of(SourceAllocationService.AllocationView view) {
        return new SourceAllocationVo(view.sourceNo(), view.mchNo(), view.tenantId(), view.scene(),
                view.allocatedFen(), view.usedFen(), view.status(), view.grantedBy(),
                view.grantedAt() == null ? null : view.grantedAt().toString(),
                view.revokedAt() == null ? null : view.revokedAt().toString(),
                view.revokeReason(), view.reuseHint());
    }
}
