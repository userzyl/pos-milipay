package com.pay.milipay.govern.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.domain.LogHashChain;
import com.pay.milipay.govern.domain.LogMasker;
import com.pay.milipay.govern.mapper.CallbackRecordQueryMapper;
import com.pay.milipay.govern.mapper.JobRecordQueryMapper;
import com.pay.milipay.govern.mapper.PayOrderTraceQueryMapper;
import com.pay.milipay.govern.repository.AccessLogRepository;
import com.pay.milipay.govern.repository.ActAsLogRepository;
import com.pay.milipay.govern.repository.ChannelApiLogRepository;
import com.pay.milipay.govern.repository.ExportAuditRepository;
import com.pay.milipay.govern.repository.LoginLogRepository;
import com.pay.milipay.govern.repository.OpLogRepository;
import com.pay.milipay.govern.repository.SecurityEventLogRepository;
import com.pay.milipay.govern.repository.ViewAsLogRepository;
import com.pay.milipay.govern.repository.model.AccessLogPO;
import com.pay.milipay.govern.repository.model.ActAsLogPO;
import com.pay.milipay.govern.repository.model.ChannelApiLogPO;
import com.pay.milipay.govern.repository.model.ExportAuditPO;
import com.pay.milipay.govern.repository.model.LoginLogPO;
import com.pay.milipay.govern.repository.model.OpLogPO;
import com.pay.milipay.govern.repository.model.SecurityEventLogPO;
import com.pay.milipay.govern.repository.model.ViewAsLogPO;
import com.pay.milipay.govern.service.LogQueryService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 日志中心实现（§15.6 / B-07 / S09）。
 *
 * <p>三条硬约束：
 * <ol>
 *   <li><b>时间区间必填且 ≤31 天</b>：防全表扫描拖垮在线库（§15.6.2）；</li>
 *   <li><b>跨租户查询必须显式带租户</b>：平台审计岗传 tenantId 或留空查全平台，
 *       但留空查询本身要再记一条审计（由控制器负责）；</li>
 *   <li><b>只读</b>：本服务不提供任何修改日志的方法；哈希链让篡改可被发现。</li>
 * </ol></p>
 *
 * <p>S09 按 category 路由到对应表：OP→op_log、LOGIN→login_log、ACCESS→access_log、
 * ACT_AS→act_as_log、VIEW_AS→view_as_log、EXPORT→export_audit、
 * CHANNEL_API/CHANNEL_INTERACTION→channel_api_log、CALLBACK→callback_record、
 * QUERY_TRACE→channel_api_log（QUERY/REFUND_QUERY 接口族）、JOB→job_record、
 * FUND_OP→op_log（资金模块/动作）、SECURITY→security_event_log。
 * API（api_log）与 ROUTE_DECISION（route_decision_log）按平台库只读表检索；
 * Mapper 未装配（单测）时返回空页并附注（宁缺不假）。哈希链校验口径仍只对 op_log。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LogQueryServiceImpl implements LogQueryService {

    /** §15.6.2：单次查询时间窗上限 31 天。 */
    private static final int MAX_WINDOW_DAYS = 31;
    /** 默认时间窗 7 天。 */
    private static final int DEFAULT_WINDOW_DAYS = 7;
    /** 分页上限 200。 */
    private static final int MAX_PAGE_SIZE = 200;

    private final OpLogRepository opLogRepository;
    private final LoginLogRepository loginLogRepository;
    private final AccessLogRepository accessLogRepository;
    private final ActAsLogRepository actAsLogRepository;
    private final ViewAsLogRepository viewAsLogRepository;
    private final ExportAuditRepository exportAuditRepository;
    private final ChannelApiLogRepository channelApiLogRepository;
    private final SecurityEventLogRepository securityEventLogRepository;

    /** §15.6：API 调用日志与路由决策日志在平台库，直接按平台只读表检索。 */
    @Autowired(required = false)
    private com.pay.milipay.govern.mapper.ApiLogQueryMapper apiLogQueryMapper;
    @Autowired(required = false)
    private com.pay.milipay.govern.mapper.RouteDecisionLogQueryMapper routeDecisionLogQueryMapper;
    @Autowired(required = false)
    private CallbackRecordQueryMapper callbackRecordQueryMapper;
    @Autowired(required = false)
    private JobRecordQueryMapper jobRecordQueryMapper;
    @Autowired(required = false)
    private PayOrderTraceQueryMapper payOrderTraceQueryMapper;

    /** 兼容旧测试/旧装配：只接 op_log 仓储，其余类别返回空页并附注。 */
    public LogQueryServiceImpl(OpLogRepository opLogRepository) {
        this(opLogRepository, null, null, null, null, null, null, null);
    }

    @Autowired
    public LogQueryServiceImpl(OpLogRepository opLogRepository,
                               LoginLogRepository loginLogRepository,
                               AccessLogRepository accessLogRepository,
                               ActAsLogRepository actAsLogRepository,
                               ViewAsLogRepository viewAsLogRepository,
                               ExportAuditRepository exportAuditRepository,
                               ChannelApiLogRepository channelApiLogRepository,
                               SecurityEventLogRepository securityEventLogRepository) {
        this.opLogRepository = opLogRepository;
        this.loginLogRepository = loginLogRepository;
        this.accessLogRepository = accessLogRepository;
        this.actAsLogRepository = actAsLogRepository;
        this.viewAsLogRepository = viewAsLogRepository;
        this.exportAuditRepository = exportAuditRepository;
        this.channelApiLogRepository = channelApiLogRepository;
        this.securityEventLogRepository = securityEventLogRepository;
    }

    @Override
    public LogPage search(SearchCommand command) {
        if (command == null || command.category() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "日志类别必填");
        }
        LocalDateTime to = command.to() == null ? LocalDateTime.now() : command.to();
        LocalDateTime from = command.from() == null ? to.minusDays(DEFAULT_WINDOW_DAYS) : command.from();
        if (from.isAfter(to)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "起始时间不能晚于结束时间");
        }
        if (from.isBefore(to.minusDays(MAX_WINDOW_DAYS))) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "单次最多查询 31 天，超范围请走导出");
        }
        int size = Math.min(Math.max(command.size(), 1), MAX_PAGE_SIZE);
        int page = Math.max(command.page(), 1);
        int offset = (page - 1) * size;

        // §15.6.1：按 category 路由到对应日志表；无平台库表的类别返回空页并附注（宁缺不假）
        return switch (command.category()) {
            case OP -> searchOp(command, from, to, offset, size);
            case LOGIN -> requireRepo(loginLogRepository, "LOGIN").paged(
                    loginLogRepository.searchCount(command.tenantId(), command.operator(),
                            command.keyword(), command.result(), from, to),
                    loginLogRepository.search(command.tenantId(), command.operator(),
                            command.keyword(), command.result(), from, to, offset, size)
                            .stream().map(this::toEntryFromLogin).toList(), offset);
            case ACCESS -> requireRepo(accessLogRepository, "ACCESS").paged(
                    accessLogRepository.searchCount(command.tenantId(), command.operator(),
                            command.keyword(), command.result(), from, to),
                    accessLogRepository.search(command.tenantId(), command.operator(),
                            command.keyword(), command.result(), from, to, offset, size)
                            .stream().map(this::toEntryFromAccess).toList(), offset);
            case ACT_AS -> requireRepo(actAsLogRepository, "ACT_AS").paged(
                    actAsLogRepository.searchCount(command.tenantId(), command.operator(),
                            command.keyword(), null, from, to),
                    actAsLogRepository.search(command.tenantId(), command.operator(),
                            command.keyword(), null, from, to, offset, size)
                            .stream().map(this::toEntryFromActAs).toList(), offset);
            case VIEW_AS -> requireRepo(viewAsLogRepository, "VIEW_AS").paged(
                    viewAsLogRepository.searchCount(command.tenantId(), command.operator(),
                            command.keyword(), null, from, to),
                    viewAsLogRepository.search(command.tenantId(), command.operator(),
                            command.keyword(), null, from, to, offset, size)
                            .stream().map(this::toEntryFromViewAs).toList(), offset);
            case EXPORT -> requireRepo(exportAuditRepository, "EXPORT").paged(
                    exportAuditRepository.searchScopedCount(command.tenantId(), command.operator(),
                            command.keyword(), command.result(), from, to),
                    exportAuditRepository.searchScoped(command.tenantId(), command.operator(),
                            command.keyword(), command.result(), from, to, offset, size)
                            .stream().map(this::toEntryFromExport).toList(), offset);
            case CHANNEL_API -> requireRepo(channelApiLogRepository, "CHANNEL_API").paged(
                    channelApiLogRepository.searchCount(command.tenantId(), command.operator(),
                            command.keyword(), command.result(), from, to),
                    channelApiLogRepository.search(command.tenantId(), command.operator(),
                            command.keyword(), command.result(), from, to, offset, size)
                            .stream().map(po -> toEntryFromChannelApi(po, false)).toList(), offset);
            case SECURITY -> requireRepo(securityEventLogRepository, "SECURITY").paged(
                    securityEventLogRepository.searchCount(command.tenantId(), command.operator(),
                            command.keyword(), null, from, to),
                    securityEventLogRepository.search(command.tenantId(), command.operator(),
                            command.keyword(), null, from, to, offset, size)
                            .stream().map(this::toEntryFromSecurity).toList(), offset);
            case CHANNEL_INTERACTION -> searchChannel(command, from, to, offset, size, null);
            case QUERY_TRACE -> searchChannel(command, from, to, offset, size, "QUERY");
            case CALLBACK -> searchCallback(command, from, to, offset, size);
            case JOB -> searchJob(command, from, to, offset, size);
            case FUND_OP -> searchFund(command, from, to, offset, size);
            case API -> apiLogQueryMapper == null
                    ? new LogPage(List.of(), 0L, false,
                            "api_log 检索未装配（单测）；生产环境按平台库只读表检索")
                    : searchApi(command, from, to, offset, size);
            case ROUTE_DECISION -> routeDecisionLogQueryMapper == null
                    ? new LogPage(List.of(), 0L, false,
                            "route_decision_log 检索未装配（单测）；生产环境按平台库只读表检索")
                    : searchRoute(command, from, to, offset, size);
        };
    }

    private LogPage searchApi(SearchCommand command, LocalDateTime from, LocalDateTime to,
                              int offset, int size) {
        String keyword = effectiveKeyword(command);
        long total = apiLogQueryMapper.searchCount(command.tenantId(), keyword,
                command.result(), from, to);
        List<LogEntry> list = apiLogQueryMapper.search(command.tenantId(), keyword,
                        command.result(), from, to, offset, size)
                .stream().map(this::toEntryFromApi).toList();
        return new LogPage(list, total, (long) offset + list.size() < total, null);
    }

    private LogPage searchRoute(SearchCommand command, LocalDateTime from, LocalDateTime to,
                                int offset, int size) {
        String keyword = effectiveKeyword(command);
        long total = routeDecisionLogQueryMapper.searchCount(command.tenantId(),
                keyword, from, to);
        List<LogEntry> list = routeDecisionLogQueryMapper.search(command.tenantId(),
                        keyword, from, to, offset, size)
                .stream().map(this::toEntryFromRoute).toList();
        return new LogPage(list, total, (long) offset + list.size() < total, null);
    }

    /** 渠道交互 / 查单：同一张 channel_api_log，QUERY_TRACE 只取查单接口族。 */
    private LogPage searchChannel(SearchCommand command, LocalDateTime from, LocalDateTime to,
                                  int offset, int size, String apiFamily) {
        if (channelApiLogRepository == null) {
            return new LogPage(List.of(), 0L, false,
                    "channel_api_log 检索未装配（单测）；生产环境按平台库只读表检索");
        }
        String keyword = effectiveKeyword(command);
        long total = channelApiLogRepository.searchScopedCount(command.tenantId(), keyword,
                command.result(), apiFamily, command.clientIp(), command.merchantNo(),
                command.serviceProviderNo(), from, to);
        List<LogEntry> list = channelApiLogRepository.searchScoped(command.tenantId(), keyword,
                        command.result(), apiFamily, command.clientIp(), command.merchantNo(),
                        command.serviceProviderNo(), from, to, offset, size)
                .stream().map(po -> toEntryFromChannelApi(po, false)).toList();
        return new LogPage(list, total, (long) offset + list.size() < total, null);
    }

    /** 回调记录：验签失败/处理失败同样可查（§15.6.1），失败不伪造成功。 */
    private LogPage searchCallback(SearchCommand command, LocalDateTime from, LocalDateTime to,
                                   int offset, int size) {
        if (callbackRecordQueryMapper == null) {
            return new LogPage(List.of(), 0L, false,
                    "callback_record 检索未装配（单测）；生产环境按平台库只读表检索");
        }
        String keyword = effectiveKeyword(command);
        long total = callbackRecordQueryMapper.searchCount(command.tenantId(), keyword,
                command.result(), null, command.clientIp(), from, to);
        List<LogEntry> list = callbackRecordQueryMapper.search(command.tenantId(), keyword,
                        command.result(), null, command.clientIp(), from, to, offset, size)
                .stream().map(this::toEntryFromCallback).toList();
        return new LogPage(list, total, (long) offset + list.size() < total, null);
    }

    /** 任务执行日志：调度/手工/重跑同表可查（§15.4.3）。 */
    private LogPage searchJob(SearchCommand command, LocalDateTime from, LocalDateTime to,
                              int offset, int size) {
        if (jobRecordQueryMapper == null) {
            return new LogPage(List.of(), 0L, false,
                    "job_record 检索未装配（单测）；生产环境按平台库只读表检索");
        }
        String keyword = effectiveKeyword(command);
        long total = jobRecordQueryMapper.searchCount(command.tenantId(), keyword,
                command.action(), command.result(), null, from, to);
        List<LogEntry> list = jobRecordQueryMapper.search(command.tenantId(), keyword,
                        command.action(), command.result(), null, from, to, offset, size)
                .stream().map(this::toEntryFromJob).toList();
        return new LogPage(list, total, (long) offset + list.size() < total, null);
    }

    /** 资金操作日志：复用 op_log，只按资金模块/动作收窄。 */
    private LogPage searchFund(SearchCommand command, LocalDateTime from, LocalDateTime to,
                               int offset, int size) {
        if (opLogRepository == null) {
            return new LogPage(List.of(), 0L, false, "op_log 检索未装配");
        }
        String keyword = effectiveKeyword(command);
        long total = opLogRepository.searchFundCount(command.tenantId(), command.operator(),
                command.module(), command.action(), keyword, from, to);
        List<LogEntry> list = opLogRepository.searchFund(command.tenantId(), command.operator(),
                        command.module(), command.action(), keyword, from, to, offset, size)
                .stream().map(po -> toEntry(po, false)).toList();
        return new LogPage(list, total, (long) offset + list.size() < total, null);
    }

    private static String effectiveKeyword(SearchCommand command) {
        if (command.traceId() != null && !command.traceId().isBlank()) {
            return command.traceId();
        }
        if (command.businessNo() != null && !command.businessNo().isBlank()) {
            return command.businessNo();
        }
        return command.keyword();
    }

    /** 仓储未装配（如单测只注入 op_log）时按空页处理并附注，不伪造数据。 */
    private Routed requireRepo(Object repository, String label) {
        if (repository == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    label + " 日志仓储未装配，无法检索");
        }
        return new Routed();
    }

    private static final class Routed {
        LogPage paged(long total, List<LogEntry> list, int offset) {
            return new LogPage(list, total, (long) offset + list.size() < total, null);
        }
    }

    @Override
    public LogEntry detail(Category category, Long id) {
        return detail(category, id, null, true);
    }

    /**
     * 带租户边界的详情：非平台审计必须命中租户谓词，防"按 id 猜跨租户日志"（§15.6.2）。
     * 详情返回脱敏快照；"查看明文"是独立动作，由控制器另行留痕。
     */
    @Override
    public LogEntry detail(Category category, Long id, String tenantId, boolean platformScope) {
        if (category == null || id == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String scopedTenant = tenantId;
        return switch (category) {
            case OP, FUND_OP -> {
                OpLogPO po = requireById(opLogRepository.findByIdScoped(id, scopedTenant));
                ensureTenant(po.tenantId, scopedTenant, platformScope);
                yield toEntry(po, true);
            }
            case LOGIN -> {
                LoginLogPO po = requireById(loginLogRepository != null
                        ? loginLogRepository.selectById(id) : null);
                ensureTenant(po.tenantId, scopedTenant, platformScope);
                yield toEntryFromLogin(po);
            }
            case ACCESS -> toEntryFromAccess(requireById(accessLogRepository != null
                    ? accessLogRepository.selectById(id) : null));
            case ACT_AS -> {
                ActAsLogPO po = requireById(actAsLogRepository != null
                        ? actAsLogRepository.selectById(id) : null);
                ensureTenant(po.targetTenantId, scopedTenant, platformScope);
                yield toEntryFromActAs(po);
            }
            case VIEW_AS -> {
                ViewAsLogPO po = requireById(viewAsLogRepository != null
                        ? viewAsLogRepository.selectById(id) : null);
                ensureTenant(po.targetTenantId, scopedTenant, platformScope);
                yield toEntryFromViewAs(po);
            }
            case EXPORT -> {
                ExportAuditPO po = requireById(exportAuditRepository != null
                        ? exportAuditRepository.selectById(id) : null);
                ensureTenant(po.tenantId, scopedTenant, platformScope);
                yield toEntryFromExport(po);
            }
            case CHANNEL_API, CHANNEL_INTERACTION, QUERY_TRACE -> {
                if (channelApiLogRepository == null) {
                    throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                            "channel_api_log 检索未装配（待接入）");
                }
                ChannelApiLogPO po = requireById(
                        channelApiLogRepository.findScoped(id, scopedTenant));
                ensureTenant(po.tenantId, scopedTenant, platformScope);
                yield toEntryFromChannelApi(po, true);
            }
            case CALLBACK -> {
                if (callbackRecordQueryMapper == null) {
                    throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                            "callback_record 检索未装配（待接入）");
                }
                yield toEntryFromCallback(requireById(
                        callbackRecordQueryMapper.findById(id, scopedTenant)));
            }
            case JOB -> {
                if (jobRecordQueryMapper == null) {
                    throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                            "job_record 检索未装配（待接入）");
                }
                yield toEntryFromJob(requireById(
                        jobRecordQueryMapper.findById(id, scopedTenant)));
            }
            case SECURITY -> {
                SecurityEventLogPO po = requireById(securityEventLogRepository != null
                        ? securityEventLogRepository.selectById(id) : null);
                ensureTenant(po.tenantId, scopedTenant, platformScope);
                yield toEntryFromSecurity(po);
            }
            case API -> apiDetail(id, scopedTenant);
            case ROUTE_DECISION -> routeDetail(id, scopedTenant);
        };
    }

    private static void ensureTenant(String rowTenant, String scopedTenant, boolean platformScope) {
        if (!platformScope && scopedTenant != null && !scopedTenant.isBlank()
                && rowTenant != null && !scopedTenant.equals(rowTenant)) {
            // 与"资源不存在"同形，避免泄露其他租户是否存在该条日志
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
    }

    private LogEntry apiDetail(Long id, String tenantId) {
        if (apiLogQueryMapper == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "api_log 检索未装配（待接入）：请检查 MapperScanner 配置");
        }
        return toEntryFromApi(requireById(apiLogQueryMapper.findByIdScoped(id, tenantId)));
    }

    private LogEntry routeDetail(Long id, String tenantId) {
        if (routeDecisionLogQueryMapper == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "route_decision_log 检索未装配（待接入）：请检查 MapperScanner 配置");
        }
        return toEntryFromRoute(requireById(
                routeDecisionLogQueryMapper.findByIdScoped(id, tenantId)));
    }
    private static <T> T requireById(T po) {
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    @Override
    public TraceView trace(String traceId) {
        return trace(traceId, null);
    }

    /**
     * traceId 链路聚合（§15.6.3）：串起"下单 → 路由 → 渠道 → 回调 → 落库"。
     * 各表按 traceId 取节点；租户管理员传 tenantId 时每张表都加租户谓词。
     */
    @Override
    public TraceView trace(String traceId, String tenantId) {
        if (traceId == null || traceId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        List<TraceNode> nodes = new ArrayList<>();
        for (OpLogPO po : opLogRepository.byTraceId(traceId)) {
            if (tenantAllowed(tenantId, po.tenantId)) {
                nodes.add(new TraceNode(po.module, po.action, "OK", po.targetRef,
                        po.createdAt, 0L));
            }
        }
        if (channelApiLogRepository != null) {
            for (ChannelApiLogPO po : channelApiLogRepository.byTraceId(traceId, tenantId)) {
                nodes.add(new TraceNode("CHANNEL", po.api,
                        po.success != null && po.success == 1 ? "SUCCESS" : "FAIL",
                        po.bizNo == null ? po.refNo : po.bizNo, po.createdAt, 0L));
            }
        }
        if (callbackRecordQueryMapper != null) {
            for (java.util.Map<String, Object> row
                    : callbackRecordQueryMapper.byTraceId(traceId, tenantId)) {
                nodes.add(new TraceNode("CALLBACK", "NOTIFY",
                        str(row, "processResult"),
                        firstNonBlank(str(row, "outTradeNo"), str(row, "payNo")),
                        localDateTime(row.get("receivedAt")), 0L));
            }
        }
        if (routeDecisionLogQueryMapper != null) {
            for (java.util.Map<String, Object> row
                    : routeDecisionLogQueryMapper.byTraceId(traceId, tenantId)) {
                nodes.add(new TraceNode("ROUTE", "DECISION",
                        str(row, "finalSourceNo") == null ? "NO_CANDIDATE" : "SELECTED",
                        str(row, "payNo"), localDateTime(row.get("decidedAt")), 0L));
            }
        }
        if (payOrderTraceQueryMapper != null) {
            for (java.util.Map<String, Object> row
                    : payOrderTraceQueryMapper.byTraceId(traceId, tenantId)) {
                nodes.add(new TraceNode("TRADE", "STATE_" + str(row, "toStatus"),
                        str(row, "source"), str(row, "payNo"),
                        localDateTime(row.get("occurredAt")), 0L));
            }
        }
        if (jobRecordQueryMapper != null) {
            for (java.util.Map<String, Object> row
                    : jobRecordQueryMapper.byTraceId(traceId, tenantId)) {
                nodes.add(new TraceNode("JOB", str(row, "jobCode"), str(row, "status"),
                        firstNonBlank(str(row, "jobNo"), str(row, "batchNo")),
                        localDateTime(row.get("plannedAt")), 0L));
            }
        }
        // 按时间轴排序；无时间的节点排最后，保持可读而不是伪造顺序
        nodes.sort(java.util.Comparator.comparing(TraceNode::occurredAt,
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())));
        List<TraceNode> timed = new ArrayList<>(nodes.size());
        LocalDateTime previous = null;
        for (TraceNode node : nodes) {
            long elapsed = previous == null || node.occurredAt() == null ? 0L
                    : java.time.Duration.between(previous, node.occurredAt()).toMillis();
            timed.add(new TraceNode(node.module(), node.action(), node.result(),
                    node.targetRef(), node.occurredAt(), Math.max(elapsed, 0L)));
            if (node.occurredAt() != null) {
                previous = node.occurredAt();
            }
        }
        return new TraceView(traceId, timed);
    }

    private static boolean tenantAllowed(String scopedTenant, String rowTenant) {
        return scopedTenant == null || scopedTenant.isBlank() || scopedTenant.equals(rowTenant);
    }

    private static String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }

    @Override
    public ChainCheck verifyChain(String tenantId, long fromLogNo, int limit) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户必填");
        }
        List<OpLogPO> rows = opLogRepository.chainSegment(tenantId, fromLogNo,
                Math.min(Math.max(limit, 1), 1000));
        if (rows.isEmpty()) {
            return new ChainCheck(tenantId, 0L, true, null, "无待校验记录");
        }
        String prev = null;
        long checked = 0;
        for (OpLogPO po : rows) {
            if (po.currHash == null || po.currHash.isBlank()) {
                // P0-12：链上出现无哈希行即断链，不能跳过——跳过等于"改得掉也看不出来"
                return new ChainCheck(tenantId, checked, false, po.logNo,
                        "链断裂：缺失哈希 log_no=" + po.logNo);
            }
            boolean ok = LogHashChain.verify(prev, po.currHash, po.logNo, po.operator,
                    po.tenantId, po.module, po.action, po.targetRef, po.afterJson,
                    po.createdAt);
            checked++;
            if (!ok) {
                return new ChainCheck(tenantId, checked, false, po.logNo,
                        "哈希不匹配：log_no=" + po.logNo);
            }
            prev = po.currHash;
        }
        return new ChainCheck(tenantId, checked, true, null, "校验通过");
    }

    /**
     * 写一条操作日志。
     *
     * <p>哈希链材料顺序必须与 {@link #verifyChain} 完全一致，否则校验必挂：
     * {@code logNo, operator, tenantId, module, action, targetRef, afterJson, createdAt}。</p>
     */
    @Override
    @Transactional
    public void appendOpLog(String tenantId, String operator, String module, String action,
                            String targetRef, String beforeJson, String afterJson, String traceId) {
        String chainTenant = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        OpLogPO lastEntry = opLogRepository.lastChainEntry(chainTenant);
        String prevHash = lastEntry == null ? null : lastEntry.currHash;
        // DATETIME(3) 只存毫秒：先截断再算哈希，否则写库取整后校验必然对不上
        LocalDateTime now = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        long logNo = lastEntry == null || lastEntry.logNo == null ? 1L : lastEntry.logNo + 1;

        String currHash = LogHashChain.compute(prevHash, logNo, operator, chainTenant, module,
                action, targetRef, afterJson, now);

        OpLogPO po = new OpLogPO();
        po.version = 0;
        po.createdBy = operator == null ? "system" : operator;
        po.logNo = logNo;
        po.operator = operator == null ? "system" : operator;
        po.tenantId = chainTenant;
        po.module = module;
        po.action = action;
        po.targetRef = targetRef;
        po.beforeJson = beforeJson;
        po.afterJson = afterJson;
        po.actAs = 0;
        po.traceId = traceId;
        po.prevHash = prevHash;
        po.currHash = currHash;
        po.createdAt = now;
        po.updatedAt = now;
        opLogRepository.insert(po);
    }

    private LogPage searchOp(SearchCommand command, LocalDateTime from, LocalDateTime to,
                             int offset, int size) {
        String keyword = effectiveKeyword(command);
        long total = opLogRepository.searchCount(command.tenantId(), command.operator(),
                command.module(), command.action(), keyword, from, to);
        List<OpLogPO> rows = opLogRepository.search(command.tenantId(), command.operator(),
                command.module(), command.action(), keyword, from, to, offset, size);
        List<LogEntry> list = rows.stream().map(po -> toEntry(po, false)).toList();
        return new LogPage(list, total, (long) offset + list.size() < total, null);
    }

    private LogEntry toEntry(OpLogPO po, boolean includeSnapshot) {
        return new LogEntry(po.id, po.logNo == null ? null : String.valueOf(po.logNo), po.tenantId,
                po.operator, po.module, po.action, po.targetRef, "OK", po.traceId,
                null, po.createdAt, po.prevHash, po.currHash,
                null, null, null, null, null, null, null, null,
                includeSnapshot ? LogMasker.maskJson(po.afterJson) : null);
    }

    private LogEntry toEntryFromLogin(LoginLogPO po) {
        return new LogEntry(po.id, null, po.tenantId, po.userId, "AUTH", po.loginType, po.entry,
                po.result, po.traceId, po.ip, po.createdAt, po.prevHash, po.currHash,
                null, null, null, null, null, null, null, null, null);
    }

    private LogEntry toEntryFromAccess(AccessLogPO po) {
        return new LogEntry(po.id, po.logNo == null ? null : String.valueOf(po.logNo), null,
                po.account, "AUTH", po.loginType, null, po.result, po.traceId, po.clientIp,
                po.loginAt, null, null, null, null, null, null, null, null, null, null, null);
    }

    private LogEntry toEntryFromActAs(ActAsLogPO po) {
        return new LogEntry(po.id, null, po.targetTenantId, po.operatorId, "ACT_AS", "ACT_AS",
                po.approvalNo, "OK", po.traceId, null, po.startAt, null, null,
                null, null, null, null, null, null, null, null, null);
    }

    private LogEntry toEntryFromViewAs(ViewAsLogPO po) {
        return new LogEntry(po.id, null, po.targetTenantId, po.operatorId, "VIEW_AS",
                po.targetRole == null ? "VIEW" : po.targetRole, null, "OK", po.traceId, null,
                po.startAt, null, null, null, null, null, null, null, null, null, null, null);
    }

    private LogEntry toEntryFromExport(ExportAuditPO po) {
        return new LogEntry(po.id, null, null, po.operator, "EXPORT",
                po.purpose == null ? "EXPORT" : po.purpose, po.exportNo,
                po.failReason == null ? "SUCCESS" : "FAIL", null, po.clientIp, po.createdAt,
                null, null, null, po.exportNo, null, null, null, null, null, null, null);
    }

    private LogEntry toEntryFromChannelApi(ChannelApiLogPO po, boolean includeSnapshot) {
        return new LogEntry(po.id, null, po.tenantId, po.createdBy, "CHANNEL", po.api,
                po.bizNo == null ? po.refNo : po.bizNo,
                po.success != null && po.success == 1 ? "SUCCESS" : "FAIL", po.traceId,
                po.clientIp, po.createdAt, null, null,
                po.channelCode, po.bizNo == null ? po.refNo : po.bizNo, po.amount, po.costMs,
                po.channelStatus, po.triggerType, null, null,
                includeSnapshot ? LogMasker.maskJson(po.snapshotJson) : null);
    }

    private LogEntry toEntryFromCallback(java.util.Map<String, Object> row) {
        String process = str(row, "processResult");
        String result = "SUCCESS".equals(process) || "IGNORED".equals(process)
                ? "SUCCESS" : "FAIL";
        String bizNo = firstNonBlank(str(row, "outTradeNo"), str(row, "payNo"));
        if (bizNo == null) {
            bizNo = str(row, "notifyId");
        }
        return new LogEntry(number(row.get("id")), null, str(row, "tenantId"),
                str(row, "channelCode"), "CALLBACK",
                "NOTIFY", bizNo, result, str(row, "traceId"), str(row, "clientIp"),
                localDateTime(row.get("receivedAt")), null, null,
                str(row, "channelCode"), bizNo, longNumber(row.get("amount")),
                intNumber(row.get("costMs")), null, "CALLBACK", str(row, "verifyResult"),
                process, "{\"notifyId\":\"" + jsonText(str(row, "notifyId"))
                        + "\",\"verify\":\"" + jsonText(str(row, "verifyResult"))
                        + "\",\"process\":\"" + jsonText(process)
                        + "\",\"amount\":" + (row.get("amount") == null ? "null"
                        : longNumber(row.get("amount")))
                        + ",\"failReason\":\"" + jsonText(str(row, "failReason")) + "\"}");
    }

    private LogEntry toEntryFromJob(java.util.Map<String, Object> row) {
        String status = str(row, "status");
        String result = "SUCCESS".equals(status) || "PARTIAL".equals(status) ? "SUCCESS"
                : "FAILED".equals(status) ? "FAIL" : status;
        String bizNo = firstNonBlank(str(row, "bizNo"),
                firstNonBlank(str(row, "batchNo"), str(row, "jobNo")));
        return new LogEntry(number(row.get("id")), null, str(row, "tenantId"),
                str(row, "operator"), "JOB", str(row, "jobCode"), bizNo, result,
                str(row, "traceId"), null, localDateTime(row.get("plannedAt")), null, null,
                null, bizNo, longNumber(row.get("amount")), intNumber(row.get("costMs")),
                null, str(row, "triggerType"), null, null,
                "{\"jobNo\":\"" + jsonText(str(row, "jobNo"))
                        + "\",\"status\":\"" + jsonText(status)
                        + "\",\"total\":" + (row.get("totalCnt") == null ? 0
                        : intNumber(row.get("totalCnt")))
                        + ",\"fail\":" + (row.get("failCnt") == null ? 0
                        : intNumber(row.get("failCnt")))
                        + ",\"failReason\":\"" + jsonText(str(row, "failReason")) + "\"}");
    }

    private static String jsonText(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private LogEntry toEntryFromApi(java.util.Map<String, Object> row) {
        Object httpCode = row.get("httpCode");
        Object method = row.get("method");
        Object path = row.get("path");
        return new LogEntry(number(row.get("id")), str(row, "logNo"), str(row, "tenantId"),
                str(row, "appId"), "API", method == null ? "CALL" : method + " " + path,
                str(row, "appId"), httpCode == null || number(httpCode) < 400 ? "SUCCESS" : "FAIL",
                str(row, "traceId"), str(row, "clientIp"), localDateTime(row.get("requestedAt")),
                null, null, null, null, null, intNumber(row.get("costMs")), null, null,
                null, null, null);
    }

    private LogEntry toEntryFromRoute(java.util.Map<String, Object> row) {
        return new LogEntry(number(row.get("id")), null, str(row, "tenantId"),
                str(row, "tenantId"), "ROUTE", "DECISION", str(row, "payNo"),
                str(row, "finalSourceNo") == null ? "NO_CANDIDATE" : "SELECTED",
                str(row, "traceId"), null, localDateTime(row.get("decidedAt")), null, null,
                null, str(row, "payNo"), null, intNumber(row.get("elapsedMs")), null, null,
                null, null, null);
    }

    private static Long number(Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }

    private static Long longNumber(Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }

    private static Integer intNumber(Object value) {
        return value instanceof Number n ? n.intValue() : null;
    }

    private static String str(java.util.Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? null : value.toString();
    }

    private static LocalDateTime localDateTime(Object value) {
        if (value instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (value instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return null;
    }

    private LogEntry toEntryFromSecurity(SecurityEventLogPO po) {
        return new LogEntry(po.id, null, po.tenantId, po.subject, "SECURITY", po.eventType,
                po.level, "OK", po.traceId, null, po.createdAt, null, null,
                null, null, null, null, null, null, null, null, null);
    }
}
