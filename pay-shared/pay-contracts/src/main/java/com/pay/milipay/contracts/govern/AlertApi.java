package com.pay.milipay.contracts.govern;

/**
 * 告警上报契约（§11.1、§15.4）。业务模块不能直接写 {@code alert_record}，
 * 统一经本契约由治理域落库，保证告警有统一编号、等级与处置入口。
 *
 * <p>{@code ruleCode} 是幂等键的一半：同一条规则对同一对象反复触发时，
 * 调用方应先用 {@link #existsOpen} 判断，避免刷屏把真正的告警淹掉。</p>
 */
public interface AlertApi {

    String CONTRACT_VERSION = "v1";

    /** 告警最低等级（P0 最严重）。 */
    String LEVEL_P1 = "P1";
    String LEVEL_P2 = "P2";

    record Alert(String alertNo, String level, String ruleCode, String objectRef) {
    }

    /**
     * 上报一条告警。
     *
     * @param level     等级 P0–P3
     * @param ruleCode  规则码
     * @param objectRef 告警对象（如 {@code WX@2026-12-01}）
     */
    Alert raise(String level, String ruleCode, String objectRef);

    /** 是否已存在同规则同对象的未恢复告警，用于避免重复上报。 */
    boolean existsOpen(String ruleCode, String objectRef);
}
