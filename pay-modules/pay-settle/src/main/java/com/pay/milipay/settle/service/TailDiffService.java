package com.pay.milipay.settle.service;

import com.pay.milipay.settle.service.LedgerService.PostResult;

/**
 * 尾差过渡科目（5901）挂账与日终重分配（V105 / §10.5）。
 *
 * <p>口径（最小闭环）：</p>
 * <ul>
 *   <li><b>挂账</b>：分账/分润分配余数等"分配总额 + 尾差 = 可分总额"的差额，经 {@link #park}
 *       记 5901 凭证（贷 5901 / 借 1001 资金已收待分配），不进平台净利（3001 不得承接尾差）；
 *       幂等键 = 租户 + 业务日期（{@code TAIL-PARK:{tenant}:{period}}），同日多次挂账须合并为一次调用。</li>
 *   <li><b>日终重分配</b>：次日结算派生前经 {@link #carryForward} 冲销上一日 5901 余额
 *       （借 5901 / 贷 2001 应付商户结算款，随下一轮结算重新分配）；冲销后 5901 余额必须归零，
 *       不为零即"不平"直接抛异常，不允许告警后继续（§10.5）。幂等键按业务日期
 *       （{@code TAIL-REV:{tenant}:{period}}），由 LedgerService 凭证唯一性保证。</li>
 *   <li>两侧凭证均 {@code bizType=TAIL_DIFF} 且仅记账腿（glOnly），不改商户余额、
 *       不进入结算五项派生口径（derive 仅按 PAY_IN/REFUND_OUT/SPLIT/ADJUST 取数）。</li>
 * </ul>
 */
public interface TailDiffService {

    /** 5901 当前余额（借 − 贷），负数=贷方挂账（正常挂账方向）。 */
    long parkedBalance(String tenantId);

    /** 挂账：当日分配余数落 5901 凭证（幂等键=租户+业务日期）。 */
    PostResult park(String tenantId, String period, long amountFen, String reason);

    /** 日终重分配：派生前冲销上一日 5901 挂账；余额为 0 时不产生凭证（幂等）。 */
    PostResult carryForward(String tenantId, String period);
}
