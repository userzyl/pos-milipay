package com.pay.milipay.settle.service;

import com.pay.milipay.settle.repository.model.WithdrawOrderPO;
import java.util.List;

/**
 * 提现服务（V105 / §10.4）：申请 → 复核（双人）→ 划付 → 回执。
 * 状态机 DRAFT → REVIEWED → SUBMITTED → PAID / REJECTED，状态值对齐 payout_order
 * （裁决 2 不新增取值）；只能提可提现余额，不可提冻结与在途。
 */
public interface WithdrawService {

    /** 申请：校验可提现余额（available）充足，生成 DRAFT 提现单。 */
    WithdrawOrderPO create(String tenantId, String mchNo, long amountFen, String accountNo, String appliedBy);

    /** 复核：双人复核且不得同人、不得为申请人、不同角色组。 */
    WithdrawOrderPO review(String tenantId, String withdrawNo, String reviewer1, String reviewer2,
                           String reviewer1Role, String reviewer2Role);

    /** 划付：available → in_transit（WITHDRAW_IN_TRANSIT），状态 SUBMITTED。 */
    WithdrawOrderPO submit(String tenantId, String withdrawNo);

    /** 回执到账：in_transit 消耗（WITHDRAW_PAID），状态 PAID。 */
    WithdrawOrderPO markPaid(String tenantId, String withdrawNo);

    /** 回执失败：in_transit 退回 available（WITHDRAW_FAILED）；&lt;3 次回 REVIEWED 可重试，≥3 次转人工。 */
    WithdrawOrderPO markFailed(String tenantId, String withdrawNo, String reason);

    /** 列表（tenantId 为空时平台跨租户，仅管理端）。 */
    List<WithdrawOrderPO> list(String tenantId);

    WithdrawOrderPO require(String tenantId, String withdrawNo);
}
