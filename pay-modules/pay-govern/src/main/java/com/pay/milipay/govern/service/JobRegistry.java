package com.pay.milipay.govern.service;

import java.util.List;
import java.util.Set;

/**
 * 38 项定时/运维任务登记（P2-13）。只描述编码、类别、财务属性、分片维度与建议 cron；
 * 执行器由 XXL-JOB/调度器实现，未接入前不得声称任务已运行。
 */
public final class JobRegistry {

    public record Definition(String code, String category, boolean financial,
                             String dimension, String cron) {
    }

    private static final Set<String> FUND = Set.of("T-01", "T-02", "T-03", "T-04", "T-05",
            "T-06", "T-07", "T-08", "T-09", "T-10");

    private static final List<Definition> ALL = build();

    private JobRegistry() {
    }

    public static List<Definition> all() {
        return ALL;
    }

    public static Definition get(String code) {
        return ALL.stream().filter(d -> d.code().equals(code)).findFirst().orElse(null);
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
        return List.copyOf(list);
    }

    private static Definition def(String code, String category, String dimension, String cron) {
        return new Definition(code, category, FUND.contains(code), dimension, cron);
    }
}
