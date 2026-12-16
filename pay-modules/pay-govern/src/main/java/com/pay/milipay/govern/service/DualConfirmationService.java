package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.govern.DualConfirmationApi;

/**
 * 双人确认服务（M07）：在契约之上补"确认/查询"运维入口。
 */
public interface DualConfirmationService extends DualConfirmationApi {

    /**
     * 第二人确认。
     *
     * @param id                 确认单
     * @param confirmerAccount   确认人账号
     * @param confirmerSessionId 确认会话；必须与发起会话不同
     * @param approve            通过/驳回
     */
    void decide(Long id, String confirmerAccount, String confirmerSessionId, boolean approve);

    /** 查询确认单（给确认人看摘要）。 */
    View detail(Long id);

    record View(Long id, String scene, String bizKey, String summary, String initiator,
                String status, String confirmer, java.time.LocalDateTime expireAt) {
    }
}
