package com.pay.milipay.govern.domain.constant;

import java.util.List;
import java.util.Set;

/**
 * 40 项定时/运维任务静态登记（§15.4.1 登记口径）。
 *
 * <p>口径：{@code 40 项 = T-01～T-38 + T-LIFECYCLE + T-REFUND-QUERY}。
 * 运行期定义以 {@code job_definition} 表为准（V53）；本类保留为
 * <b>迁移期回落与一致性校验基线</b>——CI 无库环境、DDL 未初始化时用它兜底，
 * 并用 {@code JobRegistryTest} 断言与 V53 种子逐项一致，防止两边漂移。</p>
 *
 * <p>类别与资金属性（§15.4.1）：支付补偿属 FUND、退款查询与补偿属 TRADE；
 * 两者均为资金敏感任务，适用 §15.4.4 的双人与重跑约束。</p>
 */
public final class JobRegistry {

    public record Definition(String code, String category, boolean financial,
                             String dimension, String cron) {
    }

    private static final Set<String> FUND = Set.of("T-01", "T-02", "T-03", "T-04", "T-05",
            "T-06", "T-07", "T-08", "T-09", "T-10",
            "T-20", "T-SETTLE-PAYIN", "T-GUARANTEE-COMPENSATE");

    /** 资金敏感但类别为 TRADE 的任务：退款查询与补偿（§15.4.1 明确为资金敏感）。 */
    private static final Set<String> TRADE_FINANCIAL = Set.of("T-REFUND-QUERY", "T-22");

    private static final List<Definition> ALL = build();

    private JobRegistry() {
    }

    public static List<Definition> all() {
        return ALL;
    }

    public static Definition get(String code) {
        return ALL.stream().filter(d -> d.code().equals(code)).findFirst().orElse(null);
    }

    /** M07：是否资金类任务（人工触发需双人确认）。 */
    public static boolean isFinancial(String code) {
        return code != null && (FUND.contains(code) || TRADE_FINANCIAL.contains(code));
    }

    private static List<Definition> build() {
        List<Definition> list = new java.util.ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            list.add(def(String.format("T-%02d", i), "FUND", "CHANNEL", "0 10 1 * * ?"));
        }
        for (int i = 11; i <= 17; i++) {
            list.add(def(String.format("T-%02d", i), "RECON", "CHANNEL", "0 30 2 * * ?"));
        }
        for (int i = 18; i <= 23; i++) {
            list.add(def(String.format("T-%02d", i), "TRADE", "MOD", "0 */5 * * * ?"));
        }
        for (int i = 24; i <= 27; i++) {
            list.add(def(String.format("T-%02d", i), "NOTIFY", "TENANT", "0 */1 * * * ?"));
        }
        for (int i = 28; i <= 34; i++) {
            list.add(def(String.format("T-%02d", i), "ALERT", "SINGLE", "0 */5 * * * ?"));
        }
        for (int i = 35; i <= 38; i++) {
            list.add(def(String.format("T-%02d", i), "MAINT", "SINGLE", "0 0 4 * * ?"));
        }
        // §15.4.1 登记口径的两个补充项：原实现漏登记（B-08）
        list.add(new Definition("T-LIFECYCLE", "MAINT", true, "SINGLE", "0 0 2 * * ?"));
        list.add(new Definition("T-REFUND-QUERY", "TRADE", true, "MOD", "0 */5 * * * ?"));
        // P-D3：进件回执轮询（V89 登记）
        list.add(new Definition("T-APPLYMENT-POLL", "MAINT", false, "SINGLE", "0 */10 * * * ?"));
        // V71 登记：结算入账 / 保证金抵扣补偿 / 资质审核（此前只在 FUND 集合或完全缺失，静态基线补齐）
        list.add(new Definition("T-SETTLE-PAYIN", "FUND", true, "CHANNEL", "0 30 2 * * ?"));
        list.add(new Definition("T-GUARANTEE-COMPENSATE", "FUND", true, "CHANNEL", "0 10 2 * * ?"));
        list.add(new Definition("T-KYC-REVIEW", "MAINT", false, "SINGLE", "0 0 9 * * ?"));
        // V102（S04）/ V105（S07）/ V106（S02）登记：静态基线与 job_definition 一致性（S09 收尾）
        list.add(new Definition("T-QUALIFICATION-EXPIRE", "MAINT", false, "SINGLE", "0 0 3 * * ?"));
        list.add(new Definition("T-FREEZE-EXPIRE", "FUND", true, "SINGLE", "0 40 3 * * ?"));
        // V22（T-PAYOUT-ARCHIVE / T-BALANCE-PATROL）与 T-RECON-AUTO-REGISTER：
        // 执行器已存在但此前未进静态基线，启动校验会报"执行器未登记"。
        list.add(new Definition("T-BALANCE-PATROL", "FUND", true, "SINGLE", "0 10 2 * * ?"));
        list.add(new Definition("T-PAYOUT-ARCHIVE", "FUND", true, "SINGLE", "0 20 4 * * ?"));
        list.add(new Definition("T-RECON-AUTO-REGISTER", "RECON", false, "SINGLE", "0 30 3 * * ?"));
        list.add(new Definition("T-39", "ALERT", false, "SINGLE", "0 */5 * * * ?"));
        return List.copyOf(list);
    }

    private static Definition def(String code, String category, String dimension, String cron) {
        boolean financial = FUND.contains(code) || TRADE_FINANCIAL.contains(code);
        return new Definition(code, category, financial, dimension, cron);
    }
}
