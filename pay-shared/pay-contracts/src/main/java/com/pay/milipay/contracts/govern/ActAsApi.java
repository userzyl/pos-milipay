package com.pay.milipay.contracts.govern;

/**
 * 代操作（act-as）契约（§15.2）。
 *
 * <p>代操作须双人复核 + 原因必填 + 指定被代理租户 + 单次最长 24 小时；
 * 资金划付不得代操作，调账不得走代操作；进入/退出各记一条审计，
 * 日志含实际操作人与被代理租户双字段。</p>
 */
public interface ActAsApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 校验某审批单是否已生效且仍可代操作。
     *
     * @param approvalNo     双人复核通过后生成的审批单号
     * @param operatorId     实际操作人
     * @param targetTenantId 被代理租户
     * @return true=可进入代操作
     */
    boolean canEnter(String approvalNo, String operatorId, String targetTenantId);

    /** 进入代操作：写 act_as_log（实际操作人 + 被代理租户）。 */
    void recordEnter(Entry entry);

    /** 退出代操作：追加一条退出审计，不修改进入记录（轨迹只增不改）。 */
    void recordExit(Entry entry);

    /** 代操作审计条目；scopeJson 必须是脱敏后的请求快照。 */
    record Entry(String operatorId, String agentTenantId, String targetTenantId,
                 String scopeJson, String approvalNo, java.time.LocalDateTime startAt,
                 java.time.LocalDateTime expireAt, String actionSummary, String traceId) {
    }
}
