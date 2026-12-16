package com.pay.milipay.govern.service.impl;

import com.pay.milipay.adapters.spi.ChannelApiLogBridge;
import com.pay.milipay.adapters.spi.ChannelApiLogContext;
import com.pay.milipay.adapters.spi.ChannelApiLogSink;
import com.pay.milipay.contracts.govern.LogWriteApi;
import com.pay.milipay.govern.domain.LogMasker;
import com.pay.milipay.govern.repository.ChannelApiLogRepository;
import com.pay.milipay.govern.repository.SecurityEventLogRepository;
import com.pay.milipay.govern.repository.model.ChannelApiLogPO;
import com.pay.milipay.govern.repository.model.SecurityEventLogPO;
import com.pay.milipay.govern.service.LogQueryService;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 日志写入入口（S09 / §15.6）：channel_api_log 与 security_event_log 的统一写入点。
 *
 * <p>接线点：适配器出站（ChannelApiLogBridge）、支付回调入口（INBOUND NOTIFY）、
 * 查单（QUERY/REFUND_QUERY 上下文）、资金操作（结算/划付/分账/分润/调账 op_log）。
 * 查询侧接入日志中心 {@code /v1/admin/logs/{category}}（新类别见 LogQueryService.Category）。</p>
 *
 * <p>S09 接线批扩展：
 * <ul>
 *   <li>{@link #appendOpLog}——操作日志公共入口复用治理域 {@code LogQueryService.appendOpLog}
 *       哈希链，供业务模块（保证金抵扣/退还、停用、转签、任务手工执行/重跑）一行调用；</li>
 *   <li>{@link ChannelApiLogSink}——适配器出站日志桥的实现端，启动注册 / 销毁注销。</li>
 * </ul></p>
 *
 * <p>硬约束（§15.6.4）：日志只增不改；写入失败不得阻断业务主链路——失败降级为
 * ERROR 日志留痕，由告警兜底（与 LogQueryController#auditCrossTenantQuery 同口径）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class LogWriteServiceImpl implements LogWriteApi, ChannelApiLogSink {

    private static final Logger log = LoggerFactory.getLogger(LogWriteServiceImpl.class);

    private final ChannelApiLogRepository channelApiLogRepository;
    private final SecurityEventLogRepository securityEventLogRepository;

    /** 操作日志哈希链公共入口；同模块装配，未装配（异常态）时降级留痕。 */
    @Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<LogQueryService> logQueryServiceProvider;

    public LogWriteServiceImpl(ChannelApiLogRepository channelApiLogRepository,
                               SecurityEventLogRepository securityEventLogRepository) {
        this.channelApiLogRepository = channelApiLogRepository;
        this.securityEventLogRepository = securityEventLogRepository;
    }

    /** S09：装配完成后注册适配器出站日志桥；销毁时注销，避免向已关闭写入端投递。 */
    @jakarta.annotation.PostConstruct
    public void registerBridge() {
        ChannelApiLogBridge.register(this);
    }

    @jakarta.annotation.PreDestroy
    public void unregisterBridge() {
        ChannelApiLogBridge.unregister(this);
    }

    @Override
    public void appendChannelApiLog(ChannelApiLogEntry entry) {
        try {
            if (entry == null || isBlank(entry.channelCode()) || isBlank(entry.direction())
                    || isBlank(entry.api())) {
                throw new IllegalArgumentException("渠道交互日志缺少 channelCode/direction/api");
            }
            ChannelApiLogPO po = new ChannelApiLogPO();
            po.createdAt = LocalDateTime.now();
            po.channelCode = entry.channelCode();
            po.direction = entry.direction();
            po.api = entry.api();
            po.costMs = entry.costMs();
            po.success = entry.success() == null || entry.success() ? 1 : 0;
            po.resultCode = entry.resultCode();
            po.refNo = entry.refNo();
            // 资金类字段：显式值优先；缺省时只按接口名/快照做确定性回填，不猜业务归属。
            po.tenantId = entry.tenantId();
            po.mchNo = entry.mchNo();
            po.spNo = entry.spNo();
            po.bizNo = entry.refNo();
            po.outTradeNo = entry.outTradeNo();
            po.refundNo = entry.refundNo();
            po.settleNo = entry.settleNo();
            po.sourceNo = entry.sourceNo();
            po.amount = entry.amount() != null ? entry.amount()
                    : LogMasker.amountFenOf(entry.snapshotJson());
            po.fundAction = entry.fundAction() != null
                    ? (entry.fundAction() ? 1 : 0)
                    : (LogMasker.isFundApi(entry.api()) ? 1 : 0);
            po.triggerType = entry.triggerType();
            po.channelStatus = entry.channelStatus() != null ? entry.channelStatus()
                    : isQueryApi(entry.api()) ? entry.resultCode() : null;
            po.clientIp = entry.clientIp();
            po.requestDigest = LogMasker.maskJson(entry.requestDigest());
            po.responseDigest = LogMasker.maskJson(entry.responseDigest());
            po.payloadRef = entry.payloadRef();
            // §4.11.1：快照统一脱敏，密钥/卡号/证件号/手机号/openid 不落明文
            po.snapshotJson = LogMasker.maskJson(entry.snapshotJson());
            po.traceId = entry.traceId();
            channelApiLogRepository.insert(po);
        } catch (RuntimeException e) {
            // 审计写失败不阻断业务主链路，但必须留告警痕迹
            log.error("channel_api_log 写入失败 channel={} api={}",
                    entry == null ? null : entry.channelCode(), entry == null ? null : entry.api(), e);
        }
    }

    @Override
    public void appendSecurityEventLog(SecurityEventLogEntry entry) {
        try {
            if (entry == null || isBlank(entry.eventType()) || isBlank(entry.summary())) {
                throw new IllegalArgumentException("安全事件日志缺少 eventType/summary");
            }
            SecurityEventLogPO po = new SecurityEventLogPO();
            po.createdAt = LocalDateTime.now();
            po.eventType = entry.eventType();
            po.level = isBlank(entry.level()) ? "P2" : entry.level();
            po.subject = entry.subject();
            po.tenantId = entry.tenantId();
            po.summary = entry.summary();
            po.traceId = entry.traceId();
            securityEventLogRepository.insert(po);
        } catch (RuntimeException e) {
            log.error("security_event_log 写入失败 eventType={}",
                    entry == null ? null : entry.eventType(), e);
        }
    }

    /** S09：操作日志复用治理域哈希链入口（appendOpLog）；写失败降级留痕，不阻断业务。 */
    @Override
    public void appendOpLog(OpLogEntry entry) {
        LogQueryService logQueryService = logQueryServiceProvider == null
                ? null : logQueryServiceProvider.getIfAvailable();
        if (logQueryService == null) {
            log.error("op_log 写入降级：LogQueryService 未装配 module={} action={}",
                    entry == null ? null : entry.module(),
                    entry == null ? null : entry.action());
            return;
        }
        try {
            if (entry == null || isBlank(entry.module()) || isBlank(entry.action())) {
                throw new IllegalArgumentException("操作日志缺少 module/action");
            }
            logQueryService.appendOpLog(entry.tenantId(), entry.operator(), entry.module(),
                    entry.action(), entry.targetRef(), entry.beforeJson(), entry.afterJson(),
                    entry.traceId());
        } catch (RuntimeException e) {
            log.error("op_log 写入失败 module={} action={} target={}",
                    entry == null ? null : entry.module(),
                    entry == null ? null : entry.action(),
                    entry == null ? null : entry.targetRef(), e);
        }
    }

    /** S09：适配器出站日志桥实现端——统一 OUTBOUND 方向，traceId 取链路上下文。 */
    @Override
    public void outbound(String channelCode, String api, Integer costMs, boolean success,
                         String resultCode, String refNo, String snapshotJson) {
        // 业务层调用适配器前绑定的资金上下文（租户/单号/金额/触发方），未绑定则为空。
        ChannelApiLogContext.Meta meta = ChannelApiLogContext.current();
        appendChannelApiLog(new ChannelApiLogEntry(channelCode, "OUTBOUND", api, costMs,
                success, resultCode, refNo, snapshotJson,
                com.pay.milipay.common.trace.TraceContext.traceId(),
                meta == null ? null : meta.tenantId(),
                meta == null ? null : meta.mchNo(),
                meta == null ? null : meta.spNo(),
                meta == null ? null : meta.outTradeNo(),
                meta == null ? null : meta.refundNo(),
                meta == null ? null : meta.settleNo(),
                meta == null ? null : meta.sourceNo(),
                meta == null ? null : meta.amount(),
                null,
                meta == null ? null : meta.triggerType(),
                null, null, null, null, null));
    }

    private static boolean isQueryApi(String api) {
        if (api == null) {
            return false;
        }
        String upper = api.toUpperCase(java.util.Locale.ROOT);
        return "QUERY".equals(upper) || "REFUND_QUERY".equals(upper);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
