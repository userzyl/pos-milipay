package com.pay.milipay.risk.domain.enums;

import com.pay.milipay.risk.domain.policy.RiskPolicy;

/**
 * 商户风险等级（01/19 §5.2）：LOW / MID / HIGH 三档。
 *
 * <p>26 T-87 的列注释写作 L1–L4，与业务层三档存在口径差异；本枚举以业务层为准，
 * 同时兼容历史 L1–L4 取值：L1→LOW，L2→MID，L3/L4→HIGH。无法识别的取值按最严 HIGH 处理，
 * 宁可多拦不可误放。</p>
 */
public enum RiskGrade {

    LOW("LOW", 1),
    MID("MID", 2),
    HIGH("HIGH", 3);

    private final String code;
    private final int rank;

    RiskGrade(String code, int rank) {
        this.code = code;
        this.rank = rank;
    }

    public String code() {
        return code;
    }

    public int rank() {
        return rank;
    }

    /**
     * 解析等级。null/空/未知值一律返回 HIGH（最严），避免未知等级被当作低风险放行。
     *
     * @param raw 存储值或外部输入
     * @return 非空等级
     */
    public static RiskGrade from(String raw) {
        if (raw == null || raw.isBlank()) {
            return HIGH;
        }
        return switch (raw.trim().toUpperCase()) {
            case "LOW", "L1" -> LOW;
            case "MID", "L2" -> MID;
            case "HIGH", "L3", "L4" -> HIGH;
            default -> HIGH;
        };
    }

    /** 该等级联动的结算/巡检/分账策略（01/19 §5.2 表）。 */
    public RiskPolicy policy() {
        return switch (this) {
            case LOW -> new RiskPolicy(1, 24, true, false, false);
            case MID -> new RiskPolicy(1, 12, true, false, true);
            case HIGH -> new RiskPolicy(7, 6, false, true, true);
        };
    }

    /**
     * 进件初评（01/19 §5.2 四项因子），与运行期复评叠加时取更高档。
     *
     * @param complaint     存在投诉/拒付集中
     * @param offsite       异地经营（经营地与注册地不一致）
     * @param multiSubject  法人名下多主体
     * @param licenseReady  证照齐全
     * @return 初评等级
     */
    public static RiskGrade initial(boolean complaint, boolean offsite, boolean multiSubject,
                                    boolean licenseReady) {
        if (!licenseReady) {
            return HIGH;
        }
        if (complaint && (offsite || multiSubject)) {
            return HIGH;
        }
        if (offsite && multiSubject) {
            return HIGH;
        }
        if (!complaint && !offsite && !multiSubject) {
            return LOW;
        }
        return MID;
    }
}
