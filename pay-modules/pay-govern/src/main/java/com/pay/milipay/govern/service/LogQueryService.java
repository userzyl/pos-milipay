package com.pay.milipay.govern.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 日志中心（§15.6 / B-07 / AUD-16）。
 *
 * <p>覆盖操作、登录、接口、渠道交互、回调、查单、任务、资金操作、路由决策、导出与安全事件
 * 的统一检索、traceId 链路聚合、哈希链校验与导出留痕。
 * 权限口径：审计岗可查全平台；租户管理员只看自家；跨租户查询本身再记一条审计。</p>
 */
public interface LogQueryService {

    /** 日志类别（§15.6.1 / S09：9 类映射；API 与 ROUTE_DECISION 的表在租户库，暂返回空页+附注）。 */
    enum Category {
        OP, LOGIN, API, ACCESS, ROUTE_DECISION, ACT_AS, VIEW_AS, EXPORT,
        /** V103 / S09：渠道交互日志（channel_api_log）；CHANNEL_INTERACTION 为 §15.6.1 新口径别名。 */
        CHANNEL_API,
        /** §15.6.1 渠道交互（下单/查单/退款/回调的请求与响应脱敏快照）。 */
        CHANNEL_INTERACTION,
        /** §15.6.1 回调记录（callback_record：验签/幂等/落库/应答）。 */
        CALLBACK,
        /** §15.6.1 查单记录（channel_api_log 中 QUERY / REFUND_QUERY）。 */
        QUERY_TRACE,
        /** §15.6.1 任务执行日志（job_record）。 */
        JOB,
        /** §15.6.1 资金操作日志（op_log 中结算/划付/分账/分润/调账）。 */
        FUND_OP,
        /** V103 / S09：安全事件日志（security_event_log）。 */
        SECURITY
    }

    /**
     * 检索入参；时间区间由服务层强制 ≤31 天（超出走导出）。
     * 后 5 项为 §15.6.2 统一检索补充条件；旧构造器保持兼容（全部为空）。
     */
    record SearchCommand(Category category, String tenantId, String operator, String module,
                         String action, String keyword, String result,
                         LocalDateTime from, LocalDateTime to, int page, int size,
                         String merchantNo, String serviceProviderNo, String businessNo,
                         String traceId, String clientIp) {

        public SearchCommand(Category category, String tenantId, String operator, String module,
                             String action, String keyword, String result,
                             LocalDateTime from, LocalDateTime to, int page, int size) {
            this(category, tenantId, operator, module, action, keyword, result, from, to, page,
                    size, null, null, null, null, null);
        }
    }

    /** 日志条目（已脱敏；不含请求体原文）。资金类扩展字段为空表示该类别无此维度。 */
    record LogEntry(Long id, String logNo, String tenantId, String operator, String module,
                    String action, String targetRef, String result, String traceId,
                    String clientIp, LocalDateTime occurredAt, String prevHash, String currHash,
                    String channelCode, String bizNo, Long amount, Integer costMs,
                    String channelStatus, String triggerType, String verifyResult,
                    String processResult, String snapshotJson) {
    }

    /** 分页结果；note 为空页/受限类别的口径附注（§15.6：宁缺不假），可空。 */
    record LogPage(List<LogEntry> list, long total, boolean hasMore, String note) {

        public LogPage(List<LogEntry> list, long total, boolean hasMore) {
            this(list, total, hasMore, null);
        }
    }

    /** 链路节点：按时间轴串起一次请求的全部日志。 */
    record TraceNode(String module, String action, String result, String targetRef,
                     LocalDateTime occurredAt, long elapsedMs) {
    }

    /** 链路视图。 */
    record TraceView(String traceId, List<TraceNode> nodes) {
    }

    /** 哈希链校验结果。 */
    record ChainCheck(String tenantId, long checkedCount, boolean intact, Long brokenAtLogNo,
                      String message) {
    }

    /** 统一检索。 */
    LogPage search(SearchCommand command);

    /** 单条详情；"查看明文"是独立动作，调用方须另行记审计。 */
    LogEntry detail(Category category, Long id);

    /**
     * 带租户边界的详情：平台审计可传空 tenantId；租户管理员必须传自家租户。
     * 默认实现退回旧方法仅为兼容旧测试，控制器必须用本方法。
     */
    default LogEntry detail(Category category, Long id, String tenantId, boolean platformScope) {
        return detail(category, id);
    }

    /** traceId 链路聚合（§15.6.3）。 */
    TraceView trace(String traceId);

    /** traceId 链路聚合（带租户边界）：租户管理员只看自家节点。 */
    default TraceView trace(String traceId, String tenantId) {
        return trace(traceId);
    }

    /** 哈希链校验（§15.6.4）：从 fromLogNo 起校验 limit 条。 */
    ChainCheck verifyChain(String tenantId, long fromLogNo, int limit);

    /** 写一条操作日志（带哈希链）。写入点由 AOP 统一调用，业务代码不直接写。 */
    void appendOpLog(String tenantId, String operator, String module, String action,
                     String targetRef, String beforeJson, String afterJson, String traceId);
}
