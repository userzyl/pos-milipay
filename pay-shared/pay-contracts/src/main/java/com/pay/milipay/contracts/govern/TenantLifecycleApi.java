package com.pay.milipay.contracts.govern;

/**
 * 租户生命周期六态机契约（§14.0 / P1-18）。
 *
 * <p>六态：TRIAL / ACTIVE / ARREARS / FROZEN / CLOSED（另含建单拒绝态 REJECTED）。
 * 目标态只允许这组既有状态值，迁移合法性由治理域状态机裁决——
 * 业务模块不得自行直改租户状态。</p>
 *
 * <p>为什么走契约：主体停用作业链在 pay-merchant，租户状态机在 pay-govern，
 * 跨模块只经契约调用；审批通过但状态机迁移失败时，调用方必须让作业单
 * 停留在未完成态，杜绝"作业单完成、租户未停用"的假完成。</p>
 */
public interface TenantLifecycleApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 租户状态迁移（CAS，非法迁移或并发冲突时拒绝）。
     *
     * @param tenantId 租户号
     * @param target   目标态（六态之一，如 FROZEN / CLOSED）
     * @param remark   备注；迁移到 CLOSED 时作为注销原因，不得为空
     * @throws com.pay.milipay.common.error.BizException 非法迁移 / 并发冲突 / 参数缺失
     */
    void transitionTo(String tenantId, String target, String remark);
}
