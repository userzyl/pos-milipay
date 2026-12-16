package com.pay.milipay.risk.domain.policy;

/**
 * §12.3（第 2968–2972、2984 行）风险等级联动的四项约束。
 *
 * <p>文档原文：{@code 高 | T+7 | 单笔+日累计双限 | 禁止新增接收方 | 双人复核}，
 * 且"高风险四项必须同时存在，缺一项即不合规"。所以本类<b>不给"任选其一"的入口</b>——
 * 一旦 allowNewReceiver 或 dualReview 与 T+7 不一致，就是不合规配置。</p>
 *
 * <p>另外两条纪律也在这里落地，防止调用方各自解释：
 * <ul>
 *   <li>"禁止新增接收方"只管<b>新增</b>，存量接收方与存量分账照常（第 2972 行"禁止新增分账接收方"）。</li>
 *   <li>风控不阻塞履约：退款、查询、对账<b>任何等级都可用</b>（第 2984 行）。</li>
 * </ul></p>
 */
public final class RiskLinkagePolicy {

    /** 高风险结算账期（自然日）：T+7。 */
    public static final int HIGH_SETTLEMENT_DAYS = 7;

    /** 低/中风险结算账期：T+1。 */
    public static final int NORMAL_SETTLEMENT_DAYS = 1;

    private RiskLinkagePolicy() {
    }

    /**
     * 按等级给出四项联动。等级字符串兼容历史 L1–L4 取值，未知值按 HIGH 处理（宁可多拦）。
     */
    public static RiskLevelApiLinkage of(String grade) {
        String normalized = normalize(grade);
        return switch (normalized) {
            case "LOW" -> new RiskLevelApiLinkage("LOW", NORMAL_SETTLEMENT_DAYS, null, null, true, false);
            case "MID" -> new RiskLevelApiLinkage("MID", NORMAL_SETTLEMENT_DAYS, null, null, true, false);
            default -> new RiskLevelApiLinkage("HIGH", HIGH_SETTLEMENT_DAYS, null, null, false, true);
        };
    }

    /** 中风险"两端夹逼"：日限额不低于低风险、不高于高风险。 */
    public static Long midDailyLimit(Long lowLimitFen, Long highLimitFen) {
        if (lowLimitFen == null && highLimitFen == null) {
            return null;
        }
        long lower = lowLimitFen == null ? 0L : lowLimitFen;
        if (highLimitFen == null) {
            return Math.max(lower, 0L);
        }
        return Math.max(lower, highLimitFen);
    }

    /**
     * 高风险四项自检：T+7 + 双限非空 + 禁止新增接收方 + 双人复核，缺一项即不合规。
     *
     * @return 缺失项列表；空列表表示合规
     */
    public static java.util.List<String> violations(RiskLevelApiLinkage linkage) {
        if (linkage == null) {
            return java.util.List.of("等级联动缺失");
        }
        if (!linkage.high()) {
            return java.util.List.of();
        }
        java.util.List<String> missing = new java.util.ArrayList<>();
        if (linkage.settlementDays() != HIGH_SETTLEMENT_DAYS) {
            missing.add("高风险必须 T+7 结算，当前 " + linkage.settlementDays() + " 天");
        }
        if (linkage.singleLimitFen() == null) {
            missing.add("高风险必须配置单笔限额");
        }
        if (linkage.dailyLimitFen() == null) {
            missing.add("高风险必须配置日累计限额");
        }
        if (linkage.allowNewReceiver()) {
            missing.add("高风险必须禁止新增分账接收方");
        }
        if (!linkage.dualReview()) {
            missing.add("高风险必须双人复核");
        }
        return java.util.List.copyOf(missing);
    }

    /** 规范化等级：L1→LOW、L2→MID、L3/L4→HIGH；空/未知→HIGH。 */
    public static String normalize(String grade) {
        if (grade == null || grade.isBlank()) {
            return "HIGH";
        }
        return switch (grade.trim().toUpperCase()) {
            case "LOW", "L1" -> "LOW";
            case "MID", "L2" -> "MID";
            case "HIGH", "L3", "L4" -> "HIGH";
            default -> "HIGH";
        };
    }

    /**
     * 契约形状的联动值（与 {@code RiskLevelApi.Linkage} 同构）。
     *
     * <p>不在本类直接引契约类型，是为了让 pay-risk 的 domain 层不依赖 contracts 包，
     * 保持 ArchUnit 的分层规则；转换在 service 层做一次。</p>
     */
    public record RiskLevelApiLinkage(String grade, int settlementDays, Long singleLimitFen,
                                      Long dailyLimitFen, boolean allowNewReceiver,
                                      boolean dualReview) {

        public boolean high() {
            return "HIGH".equals(grade);
        }
    }
}
