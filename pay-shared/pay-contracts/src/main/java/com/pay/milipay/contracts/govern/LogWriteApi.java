package com.pay.milipay.contracts.govern;

/**
 * 日志写入契约（S09 / §15.6）：渠道交互日志与安全事件日志的统一写入入口。
 *
 * <p>为什么走契约：写入点分散在渠道调用、回调验签、鉴权越权等各模块链路里（由后续
 * "接线批"逐点接入），治理域不能反向依赖业务模块，因此与 {@link ApprovalApi} 同构，
 * 由业务侧通过本契约调用，实现方在 pay-govern。</p>
 *
 * <p>两条硬约束：
 * <ol>
 *   <li><b>只增不改</b>：两张表为日志表，写入失败不得阻断业务主链路（实现方内部兜底）；</li>
 *   <li><b>脱敏快照</b>：渠道报文按 §4.11.1 脱敏后入 snapshot_json，不落密钥与原文。</li>
 * </ol></p>
 */
public interface LogWriteApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 写一条渠道交互日志（下单 / 查单 / 退款 / 回调的请求与响应脱敏快照，§15.6.1）。
     *
     * @param entry 渠道 / 方向 / 接口 / 耗时 / 成败 / 结果码 / 关联单号 / 脱敏快照 / traceId
     */
    void appendChannelApiLog(ChannelApiLogEntry entry);

    /**
     * 写一条安全事件日志（越权 / 验签失败 / 异常登录 / 密钥访问，§15.6.1）。
     *
     * @param entry 事件类型 / 等级 / 主体 / 关联租户 / 摘要 / traceId
     */
    void appendSecurityEventLog(SecurityEventLogEntry entry);

    /**
     * 写一条操作日志（S09 接线批：保证金抵扣/退还、停用、转签、任务手工执行/重跑等
     * 入口的操作人/动作/对象/摘要留痕）。实现方复用治理域 appendOpLog 哈希链公共入口；
     * 写入失败不得阻断业务主链路（实现方内部兜底降级）。
     *
     * @param entry 操作人 / 动作 / 对象 / 摘要（beforeJson / afterJson 可空）
     */
    void appendOpLog(OpLogEntry entry);

    /** 操作日志条目。module/action 对应 op_log.module / op_log.action。 */
    record OpLogEntry(String tenantId, String operator, String module, String action,
                      String targetRef, String beforeJson, String afterJson, String traceId) {
    }

    /**
     * 渠道交互日志条目。direction：OUTBOUND（平台→渠道）/ INBOUND（渠道→平台回调）。
     *
     * <p>资金类扩展字段（tenantId / outTradeNo / refundNo / settleNo / amount / fundAction 等）
     * 可为空；为空时实现方按 refNo 与快照尽力回填，不伪造。snapshotJson 必须已脱敏
     * （卡号/证件/手机号/密钥/openid 一律掩码，§4.11.1）。</p>
     */
    record ChannelApiLogEntry(String channelCode, String direction, String api, Integer costMs,
                              Boolean success, String resultCode, String refNo,
                              String snapshotJson, String traceId, String tenantId,
                              String mchNo, String spNo, String outTradeNo, String refundNo,
                              String settleNo, String sourceNo, Long amount, Boolean fundAction,
                              String triggerType, String channelStatus, String clientIp,
                              String requestDigest, String responseDigest, String payloadRef) {

        /** 兼容旧调用（S09 基础批）：资金字段为空，由实现方按快照/接口名尽力回填。 */
        public ChannelApiLogEntry(String channelCode, String direction, String api, Integer costMs,
                                  Boolean success, String resultCode, String refNo,
                                  String snapshotJson, String traceId) {
            this(channelCode, direction, api, costMs, success, resultCode, refNo, snapshotJson,
                    traceId, null, null, null, null, null, null, null, null, null, null, null,
                    null, null, null, null);
        }
    }

    /** 安全事件日志条目。level：P0 / P1 / P2 / P3。 */
    record SecurityEventLogEntry(String eventType, String level, String subject, String tenantId,
                                 String summary, String traceId) {
    }
}
