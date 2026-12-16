package com.pay.milipay.settle.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.time.LocalDate;

/**
 * §10.3（第 2756 行）结算时点：D1 与 T+1 是<b>两个计日基准</b>，不是两种周期。
 *
 * <p>{@code D} = 交易日，{@code D1} = 交易次日；{@code T} = 该批次渠道对账完成日，
 * {@code T+1} = 对账完成次日。正常情况两者同一天；渠道对账延迟时分离，
 * <b>以较晚者为准</b>。</p>
 *
 * <p>关键纪律：{@code T} 为空（对账未完成）时<b>不得出结算单</b>，
 * 不能用 D1 顶上——那等于用"平台自己算的"替代"渠道确认过的"。</p>
 */
public final class SettlementTiming {

    private SettlementTiming() {
    }

    /**
     * 计算生效结算日：取 {@code D1} 与 {@code T+1} 的较晚者。
     *
     * @param tradeDate          交易日 D（账期内的交易日期）
     * @param reconCompletedDate 该批次渠道对账完成日 T；为 null 表示未完成对账
     * @throws BizException 对账未完成时拒绝计算
     */
    public static LocalDate effectiveSettleDate(LocalDate tradeDate, LocalDate reconCompletedDate) {
        if (tradeDate == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "结算时点缺少交易日 D");
        }
        if (reconCompletedDate == null) {
            // 第 2756 行：未完成对账不得出结算单
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "渠道对账未完成（T 为空），不得出结算单（§10.3）");
        }
        LocalDate d1 = tradeDate.plusDays(1);
        LocalDate t1 = reconCompletedDate.plusDays(1);
        return d1.isAfter(t1) ? d1 : t1;
    }

    /**
     * 以哪个基准计日（跨日/跨节假日必须显式写明，第 2756 行）。
     *
     * @return {@code D1}、{@code T+1} 或 {@code D1=T+1}（同日）
     */
    public static String basisOf(LocalDate tradeDate, LocalDate reconCompletedDate) {
        // 先做一次校验，保证 null 输入在这里就抛错而不是静默返回基准名
        effectiveSettleDate(tradeDate, reconCompletedDate);
        LocalDate d1 = tradeDate.plusDays(1);
        LocalDate t1 = reconCompletedDate.plusDays(1);
        if (d1.equals(t1)) {
            return "D1=T+1";
        }
        return t1.isAfter(d1) ? "T+1" : "D1";
    }

    /** 生效结算日未到时不得生成结算单（防止渠道延迟时提前出单）。 */
    public static void assertReached(LocalDate effectiveSettleDate, LocalDate today) {
        if (today == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "缺少当前日期");
        }
        if (today.isBefore(effectiveSettleDate)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "未到生效结算日 " + effectiveSettleDate + "（今日 " + today
                            + "），不得提前生成结算单（§10.3）");
        }
    }
}
