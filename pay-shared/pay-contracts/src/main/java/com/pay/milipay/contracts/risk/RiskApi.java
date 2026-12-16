package com.pay.milipay.contracts.risk;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 风控同步判定契约（02/13、01/19 §2–§4）。
 *
 * <p>调用方在办理资金动作（下单、分账、结算、退款之外的冻结）前同步调用 {@link #evaluate}；
 * 司法保全检查 {@link #underLegalHold} 用于归档/销毁/清理及资金动作前置阻断。</p>
 *
 * <p>失败语义固定为 fail-closed：实现方超时或内部故障时必须返回 REJECT，
 * 不得返回 PASS，也不得抛异常让调用方自行猜测。</p>
 */
public interface RiskApi {

    String CONTRACT_VERSION = "v1";

    /** 判定结论：通过（PASS）/ 拒绝（REJECT，硬拦）/ 转人工（REVIEW）。 */
    String DECISION_PASS = "PASS";
    String DECISION_REJECT = "REJECT";
    String DECISION_REVIEW = "REVIEW";

    /**
     * 同步判定请求。
     *
     * @param tenantId    租户标识，必填；缺失按 fail-closed 处理
     * @param mchNo       商户号；交易场景必填，用于名单 MCH 对象匹配
     * @param payNo       支付单号；非交易场景为空（命中记录可不挂单）
     * @param scene       支付场景编码（NATIVE/JSAPI/...）
     * @param amountFen   金额，单位分；非交易场景传 0
     * @param region      交易地区/归属地编码，用于 REGION 维度
     * @param ipHash      来源 IP 的 SHA-256（契约不接收明文 IP）
     * @param deviceHash  设备指纹 SHA-256
     * @param occurAt     发生时刻；TIME 维度按小时判定，为空按当前时间
     * @param recentCount 调用方统计的窗口内频次；风控不查交易库，避免跨域耦合
     */
    record RiskRequest(String tenantId, String mchNo, String payNo, String scene, long amountFen,
                       String region, String ipHash, String deviceHash, LocalDateTime occurAt,
                       int recentCount) {
    }

    /**
     * 命中项。{@code ruleVersion} 必须非空，保证半年后仍能回溯“当时哪条规则、什么版本”。
     *
     * @param ruleNo      规则号；名单命中时为名单记录号
     * @param ruleVersion 规则版本；名单命中固定为 {@link #LIST_VERSION}
     * @param action      该命中建议动作 PASS/REVIEW/BLOCK
     * @param hitValue    命中的实际值（已脱敏或哈希）
     * @param hitType     RULE 或 LIST，仅用于可解释性，不落库
     */
    record Hit(String ruleNo, String ruleVersion, String action, String hitValue, String hitType) {
    }

    /** 名单命中在命中记录中的版本占位，避免伪造规则版本。 */
    String LIST_VERSION = "LIST";

    /**
     * 判定结果。
     *
     * @param decision PASS/REJECT/REVIEW
     * @param hits     全部命中项（含被白名单豁免的项，豁免也要留痕）
     * @param reason   OK 或失败原因（RISK_UNAVAILABLE / LEGAL_HOLD / NO_TENANT 等）
     */
    record RiskDecision(String decision, List<Hit> hits, String reason) {

        public RiskDecision {
            hits = hits == null ? List.of() : List.copyOf(hits);
        }

        public static RiskDecision pass(List<Hit> hits) {
            return new RiskDecision(DECISION_PASS, hits, "OK");
        }

        public static RiskDecision review(List<Hit> hits) {
            return new RiskDecision(DECISION_REVIEW, hits, "OK");
        }

        public static RiskDecision reject(List<Hit> hits, String reason) {
            return new RiskDecision(DECISION_REJECT, hits, reason);
        }

        public boolean passed() {
            return DECISION_PASS.equals(decision);
        }

        public boolean rejected() {
            return DECISION_REJECT.equals(decision);
        }

        public boolean reviewRequired() {
            return DECISION_REVIEW.equals(decision);
        }
    }

    /**
     * 同步判定。不得返回 null；不得吞掉异常后返回 PASS。
     *
     * @param request 判定请求
     * @return 判定结果；超时/故障为 REJECT + reason=RISK_UNAVAILABLE
     */
    RiskDecision evaluate(RiskRequest request);

    /**
     * 主体作用域。查询时按“同 tenant 下 TENANT/MCH/ACCOUNT/ORDER 任一 ACTIVE 即命中”
     * 继承，避免 MCH/ACCOUNT 保全漏过退款、结算、划付（F-12 / P0-1）。
     *
     * @param tenantId  租户
     * @param mchNo     商户号；非交易场景可为空
     * @param accountNo 账户号；可为空
     * @param payNo     支付单号；可为空
     */
    record HoldScope(String tenantId, String mchNo, String accountNo, String payNo) {
    }

    /**
     * 司法保全检查（01/19 §8.1）。存在覆盖该主体的 ACTIVE 保全即返回 true。
     *
     * @param tenantId  租户
     * @param scopeType MCH / ACCOUNT / ORDER / TENANT
     * @param scopeRef  范围标识（如商户号、账户号、支付单号、租户号）
     * @return true 表示必须阻断归档、销毁、清理及约定的资金动作
     */
    boolean underLegalHold(String tenantId, String scopeType, String scopeRef);

    /**
     * 作用域继承检查：同一租户下 TENANT/MCH/ACCOUNT/ORDER 任一 ACTIVE 保全即阻断。
     * 参数缺失或查询失败一律返回 true（fail-closed）。
     */
    default boolean underLegalHold(HoldScope scope) {
        if (scope == null || scope.tenantId() == null || scope.tenantId().isBlank()) {
            return true;
        }
        return underLegalHold(scope.tenantId(), "TENANT", scope.tenantId());
    }
}
