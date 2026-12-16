package com.pay.milipay.govern.domain.lifecycle;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * §14.2（第 3104–3114 行）账龄分级停机。
 *
 * <p><b>逾期天数是唯一输入</b>（第 3102 行）。四档严按文档：
 * <ul>
 *   <li>L1 逾期 1–7 天：不停任何能力，仅横幅 + 每日提醒</li>
 *   <li>L2 逾期 8–15 天：只停新增三件（新增商户 / 号源 / 应用）</li>
 *   <li>L3 逾期 16–30 天：停后台非资金写；<b>交易不停</b>；后台退款保留但双人复核 + 限额 + 留痕</li>
 *   <li>L4 逾期 &gt; 30 天：停新下单；在途继续跑完</li>
 * </ul></p>
 *
 * <p>三条纪律必须由调用方遵守，本类只提供判定：
 * <ol>
 *   <li>系统可自动升到 L3；<b>升 L4 必须人工确认</b>（第 3114 行）</li>
 *   <li>缴费入账即降档、不等账期；<b>L4 恢复额外需人工复核</b></li>
 *   <li>每次升降档写一条<b>不可修改</b>记录</li>
 * </ol></p>
 *
 * <p>为什么 L3 不停交易（第 3112 行）：此时商户还有现金流，一刀切断收款会让它无法还款，
 * 与催收目的相反。为什么 L4 只停"新"：掐断在途等于制造一批永久未知单。</p>
 */
public enum DegradeLevel {

    /** 无欠费。 */
    L0(0, "正常"),
    /** 逾期 1–7 天：不停任何能力。 */
    L1(1, "提示"),
    /** 逾期 8–15 天：只停新增商户 / 号源 / 应用。 */
    L2(2, "限新增"),
    /** 逾期 16–30 天：停后台非资金写，交易不停，退款例外需双人。 */
    L3(3, "后台限制写"),
    /** 逾期 > 30 天：停新下单，在途继续跑完。 */
    L4(4, "停新交易");

    private final int rank;
    private final String label;

    DegradeLevel(int rank, String label) {
        this.rank = rank;
        this.label = label;
    }

    public int rank() {
        return rank;
    }

    public String label() {
        return label;
    }

    /**
     * 按逾期天数定档（唯一输入）。
     *
     * @param overdueDays 逾期天数；≤0 视为无欠费
     */
    public static DegradeLevel ofOverdueDays(long overdueDays) {
        if (overdueDays <= 0) {
            return L0;
        }
        if (overdueDays <= 7) {
            return L1;
        }
        if (overdueDays <= 15) {
            return L2;
        }
        if (overdueDays <= 30) {
            return L3;
        }
        return L4;
    }

    /** 以到期日为锚算逾期天数（逾期天数 = 今天 − 到期日）。 */
    public static DegradeLevel of(LocalDate dueDate, LocalDate today) {
        if (dueDate == null || today == null) {
            return L0;
        }
        return ofOverdueDays(ChronoUnit.DAYS.between(dueDate, today));
    }

    /** L4 及以上是否可由系统自动到达：<b>否</b>，必须人工确认（第 3114 行）。 */
    public boolean requiresManualConfirmOnEnter() {
        return this == L4;
    }

    /** 是否停止"新增商户 / 号源 / 应用"（L2 起）。 */
    public boolean stopsNewOnboarding() {
        return rank >= 2;
    }

    /** 是否停止后台非资金写（L3 起）。 */
    public boolean stopsBackOfficeNonMoneyWrite() {
        return rank >= 3;
    }

    /** 是否停止新下单（仅 L4）。注意"新"——在途不在此列。 */
    public boolean stopsNewTrade() {
        return rank >= 4;
    }

    /** 交易本身在 L3 仍可进行（第 3112 行刻意设计）。 */
    public boolean tradeStillAllowed() {
        return rank < 4;
    }

    /** L1 不停任何能力，只做提示（横幅 + 每日提醒）。 */
    public boolean notificationOnly() {
        return this == L1;
    }

    /** 后台退款在 L3 保留，但必须双人复核 + 限额 + 留痕。 */
    public boolean backOfficeRefundNeedsDualReview() {
        return rank >= 3;
    }

    /**
     * §14.3（第 3116–3123 行）"停机永不停"的四类能力位。
     *
     * <p>判违规的可操作标准（第 3125 行）：把停服理解为<b>能力位集合</b>而不是一个开关；
     * 只要某个能力位因为"它所在模块被整块停用"而被动关闭，就是违规。</p>
     */
    public enum Capability {
        /** 不停退款：受理、查单重试、预冻结释放、状态查询、通知、分账回退。 */
        REFUND,
        /** 不停对账：账单拉取解析、明细+汇总比对、差异入池、处置调账、对账单下载。 */
        RECON,
        /** 不停在途处理：查单、补单、超时关单、回调幂等、通知重投、冻结超时释放。 */
        IN_FLIGHT,
        /** 不停记账与结算：结算单生成、分润记账、余额流水查询、账单下载、日志查询、保全只读。 */
        BOOKING_AND_SETTLE
    }

    /**
     * 该能力位在此档位是否仍可用。<b>四类能力在任何档位都可用</b>——
     * 这不是"配置成 true"，而是文档的硬约束；写成常量便于断言与代码审查。
     */
    public boolean capabilityAllowed(Capability capability) {
        if (capability == null) {
            throw new IllegalArgumentException("能力位必填");
        }
        // 四类永不停：任何等级都返回 true，避免有人"按等级削弱"改出违规
        return switch (capability) {
            case REFUND, RECON, IN_FLIGHT, BOOKING_AND_SETTLE -> true;
        };
    }

    /** 全部永不停能力位（供启动自检与控制台展示）。 */
    public static List<Capability> alwaysOnCapabilities() {
        return List.of(Capability.values());
    }

    /**
     * 升降档合法性：可自动升到 L3，升 L4 必须人工；降档（缴费）任意跨度允许但立即生效。
     *
     * @param to              目标档位
     * @param manualConfirmed 是否已人工确认（仅升 L4 时必需）
     */
    public boolean canAutoTransitionTo(DegradeLevel to, boolean manualConfirmed) {
        if (to == null) {
            return false;
        }
        if (to.rank > rank) {
            // 升档：L4 必须人工确认，L1–L3 可自动
            return !to.requiresManualConfirmOnEnter() || manualConfirmed;
        }
        // 降档（缴费入账）：立即生效，任意跨度；L4 恢复额外人工复核由调用方另行校验
        return true;
    }
}
