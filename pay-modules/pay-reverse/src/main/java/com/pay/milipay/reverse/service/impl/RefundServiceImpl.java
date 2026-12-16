package com.pay.milipay.reverse.service.impl;

import com.pay.milipay.reverse.domain.statemachine.RefundStateMachine;
import com.pay.milipay.reverse.repository.Query;
import com.pay.milipay.reverse.repository.Update;
import com.pay.milipay.reverse.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.adapters.spi.ChannelApiLogContext;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.contracts.channel.ChannelAdapterProviderApi;
import com.pay.milipay.contracts.notify.NotifyApi;
import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.reverse.repository.model.IdempotencyRecordPO;
import com.pay.milipay.reverse.repository.model.RefundOrderPO;
import com.pay.milipay.reverse.repository.model.RefundOrderTracePO;
import com.pay.milipay.reverse.repository.RefundIdempotencyRepository;
import com.pay.milipay.reverse.repository.RefundOrderRepository;
import com.pay.milipay.reverse.repository.RefundOrderTraceRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 退款申请与状态推进（P2-08 核心）。
 *
 * <p>可退基数 = 支付金额 − 已成功退款 − 处理中/已冻结退款；申请即占用额度，未知态保持
 * PROCESSING 不丢冻结。真实渠道退款需凭据，simulation 只返回 PROCESSING，不伪造成功。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class RefundServiceImpl implements RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundServiceImpl.class);
    private static final List<String> OCCUPIED_STATUS =
            List.of("APPLIED", "APPROVING", "PROCESSING", "SUCCESS");

    private final RefundOrderRepository refundMapper;
    private final RefundOrderTraceRepository traceMapper;
    private final RefundIdempotencyRepository idempotencyMapper;
    private final TradeQueryApi tradeQueryApi;
    private final Map<String, ChannelAdapter> adapters;

    /** M08：按"下单时那个号源"装配适配器；未装配（单测）时回落进程内全局适配器。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ChannelAdapterProviderApi channelAdapterProvider;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final org.springframework.beans.factory.ObjectProvider<NotifyApi> notifyApiProvider;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi>
            riskApiProvider;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi>
            freezeApiProvider;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi>
            governApiProvider;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.merchant.MerchantQueryApi>
            merchantQueryApiProvider;

    /** FIN-06：分账回退为可选依赖；模块未启用时按“无分账”处理。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.contracts.settle.SplitReverseApi splitReverseApi;

    /** F04：系统退款前校验异常单处于 REFUND_PENDING；未装配（单测）时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.trade.AbnormalRefundApi> abnormalRefundApiProvider;

    /**
     * §9.8：退款与拒付互斥。未装配（单测）时跳过；生产环境由 Spring 注入，
     * 存在未结拒付争议时禁止用退款结案。
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.reverse.repository.ChargebackCaseRepository chargebackCaseRepository;

    public RefundServiceImpl(RefundOrderRepository refundMapper, RefundOrderTraceRepository traceMapper,
                         RefundIdempotencyRepository idempotencyMapper, TradeQueryApi tradeQueryApi,
                         List<ChannelAdapter> adapterList, TransactionTemplate transactionTemplate,
                         ObjectMapper objectMapper,
                         org.springframework.beans.factory.ObjectProvider<NotifyApi> notifyApiProvider,
                         org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi>
                                 riskApiProvider,
                         org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi>
                                 freezeApiProvider,
                         org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi>
                                 governApiProvider,
                         org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.merchant.MerchantQueryApi>
                                 merchantQueryApiProvider) {
        this.refundMapper = refundMapper;
        this.traceMapper = traceMapper;
        this.idempotencyMapper = idempotencyMapper;
        this.tradeQueryApi = tradeQueryApi;
        Map<String, ChannelAdapter> map = new LinkedHashMap<>();
        adapterList.forEach(a -> map.put(a.channelCode(), a));
        this.adapters = Map.copyOf(map);
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.notifyApiProvider = notifyApiProvider;
        this.riskApiProvider = riskApiProvider;
        this.freezeApiProvider = freezeApiProvider;
        this.governApiProvider = governApiProvider;
        this.merchantQueryApiProvider = merchantQueryApiProvider;
    }

    public RefundView apply(ApplyCommand command) {
        validate(command);
        Optional<IdempotencyRecordPO> idem = findIdem(command.tenantId(), command.outRefundNo());
        if (idem.isPresent()) {
            if (!idem.get().requestHash.equals(requestHash(command))) {
                throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
            }
            bump(idem.get());
            return readView(idem.get(), command);
        }
        // 开放 API 与商户端共用同一套冻结/行锁/状态机：先落 APPLIED（锁内校验可退基数），
        // 再审核、执行；不再走“直接提交渠道、冻结可选”的旁路。
        RefundView applied = applyPending(command);
        if (!"APPLIED".equals(applied.status())) {
            return applied;
        }
        // M-05：超过自动批准上限（min(配置, 商户单笔上限)）必须留在 APPLIED，走人工双人审批。
        if (command.amount() > autoApproveLimitFen(command)) {
            return applied;
        }
        approve(command.tenantId(), applied.refundNo(), "API_APPROVER");
        return execute(command.tenantId(), applied.refundNo(), "API_EXECUTOR");
    }

    /**
     * 自动批准上限（分）= min(`trade.refund.auto_approve_limit`, 商户单笔上限)。
     * 配置缺失按 0 处理（资金类 fail-safe）；商户上限缺失视为不额外收紧。
     */
    private long autoApproveLimitFen(ApplyCommand command) {
        com.pay.milipay.contracts.govern.GovernApi govern = governApiProvider == null
                ? null : governApiProvider.getIfAvailable();
        long configured = govern == null ? 0L : govern.refundAutoApproveLimitFen().orElse(0L);
        com.pay.milipay.contracts.merchant.MerchantQueryApi merchant = merchantQueryApiProvider == null
                ? null : merchantQueryApiProvider.getIfAvailable();
        long merchantSingle = Long.MAX_VALUE;
        if (merchant != null) {
            com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot pay =
                    tradeQueryApi.find(command.tenantId(), command.payNo()).orElse(null);
            if (pay != null) {
                merchantSingle = merchant.limits(command.tenantId(), pay.mchNo())
                        .map(com.pay.milipay.contracts.merchant.MerchantQueryApi.LimitSnapshot::singleLimit)
                        .filter(java.util.Objects::nonNull)
                        .orElse(Long.MAX_VALUE);
            }
        }
        return Math.min(configured, merchantSingle);
    }

    @Override
    public RefundView applyPending(ApplyCommand command) {
        // 空行 FOR UPDATE 可能取间隙锁；并发插入死锁时在新事务重试一次（R4-P2-1）。
        try {
            return doApplyPending(command);
        } catch (org.springframework.dao.PessimisticLockingFailureException first) {
            return doApplyPending(command);
        }
    }

    private RefundView doApplyPending(ApplyCommand command) {
        validate(command);
        // §9.4 券类退券：券域尚未接入（TODO: 券域对接后按分摊金额退券、过期券不退）。
        // 明确返回"券能力未开通"，不允许静默忽略券分摊金额。
        if (command.couponAmountFen() != null && command.couponAmountFen() > 0) {
            throw new BizException(CommonErrorCode.CAPABILITY_NOT_ENABLED,
                    "券能力未开通：暂不支持券类退券，请使用无券金额发起退款");
        }
        final RefundView[] holder = new RefundView[1];
        // 同一原单的申请必须串行：锁 refund_order 上该 pay_no 的行，再查占用与插入。
        transactionTemplate.executeWithoutResult(status -> {
            RefundOrderPO existing = refundMapper.selectOne(new Query<RefundOrderPO>()
                    .eq("tenant_id", command.tenantId()).eq("out_refund_no", command.outRefundNo())
                    .last("FOR UPDATE"));
            if (existing != null) {
                if (!sameApply(existing, command)) {
                    throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
                }
                holder[0] = toView(existing);
                return;
            }
            // 锁原单已有退款行（无行时由 idx_2 间隙锁串行化），防不同 outRefundNo 并发超退。
            // F13：必须带租户谓词，禁止跨租户锁单。
            refundMapper.selectForUpdateByPayNo(command.tenantId(), command.payNo());
            TradeQueryApi.PaySnapshot pay = tradeQueryApi.find(command.tenantId(), command.payNo())
                    .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "原单不存在"));
            com.pay.milipay.contracts.risk.RiskApi risk = riskApiProvider.getIfAvailable();
            if (risk == null) {
                throw new BizException(CommonErrorCode.RISK_REJECTED, "风控服务不可用，禁止退款");
            }
            if (risk.underLegalHold(new com.pay.milipay.contracts.risk.RiskApi.HoldScope(
                    command.tenantId(), pay.mchNo(), null, command.payNo()))) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "司法保全中，禁止退款");
            }
            if (!"SUCCESS".equals(pay.status()) && !"PARTIAL_REFUNDED".equals(pay.status())) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "原单未支付成功，不能退款");
            }
            // §9.8：拒付不能用退款结案——存在未结拒付/争议时直接拒绝，避免账上一笔退款、银行侧一笔拒付。
            if (hasOpenChargeback(command.tenantId(), pay.payNo())) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "拒付不能用退款结案：该支付单存在未结拒付/争议，请走争议处置");
            }
            long occupied = occupiedAmount(command.tenantId(), pay.payNo());
            long base = paidAmountOf(pay) - occupied;
            if (command.amount() <= 0 || command.amount() > base) {
                throw new BizException(CommonErrorCode.REFUND_EXCEED,
                        "可退 " + base + " 分，申请 " + command.amount() + " 分");
            }
            RefundOrderPO po = new RefundOrderPO();
            po.refundNo = "RF" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
            po.outRefundNo = command.outRefundNo();
            po.payNo = command.payNo();
            po.tenantId = command.tenantId();
            po.amount = command.amount();
            po.refundableBefore = base;
            po.refundableAfter = base - command.amount();
            po.reasonCode = command.reasonCode() == null ? "OTHER" : command.reasonCode();
            po.status = "APPLIED";
            po.appliedBy = command.appliedBy() == null ? "SYSTEM" : command.appliedBy();
            try {
                refundMapper.insert(po);
            } catch (org.springframework.dao.DuplicateKeyException duplicate) {
                RefundOrderPO raced = refundMapper.selectOne(new Query<RefundOrderPO>()
                        .eq("tenant_id", command.tenantId())
                        .eq("out_refund_no", command.outRefundNo()).last("FOR UPDATE"));
                if (raced != null && sameApply(raced, command)) {
                    holder[0] = toView(raced);
                    return;
                }
                throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
            }
            insertTrace(po, "", "APPLIED", "MERCHANT", po.appliedBy, null);
            holder[0] = toView(po);
        });
        return holder[0];
    }

    private static boolean sameApply(RefundOrderPO existing, ApplyCommand command) {
        return java.util.Objects.equals(existing.payNo, command.payNo())
                && existing.amount != null && existing.amount == command.amount();
    }

    @Override
    public RefundView applySystemRefund(SystemRefundCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.payNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (command.channelAmountFen() <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID, "渠道实收金额必须大于 0");
        }
        assertAbnormalRefundPending(command);
        String outRefundNo = "ABN" + command.payNo();
        final RefundOrderPO[] holder = new RefundOrderPO[1];
        transactionTemplate.executeWithoutResult(status -> {
            RefundOrderPO existing = refundMapper.selectOne(new Query<RefundOrderPO>()
                    .eq("tenant_id", command.tenantId()).eq("out_refund_no", outRefundNo)
                    .last("FOR UPDATE"));
            if (existing != null) {
                holder[0] = existing;
                return;
            }
            // 只锁退款行防重，不校验原单状态（本地失败、渠道成功）
            refundMapper.selectForUpdateByPayNo(command.tenantId(), command.payNo());
            RefundOrderPO po = new RefundOrderPO();
            po.refundNo = "RF" + System.currentTimeMillis()
                    + UUID.randomUUID().toString().substring(0, 4);
            po.outRefundNo = outRefundNo;
            po.payNo = command.payNo();
            po.tenantId = command.tenantId();
            po.amount = command.channelAmountFen();
            po.refundableBefore = command.channelAmountFen();
            po.refundableAfter = 0L;
            po.reasonCode = "ABNORMAL_REFUND";
            po.status = "APPROVING";
            po.appliedBy = "SYSTEM";
            po.approvedBy = "SYSTEM_APPROVER";
            refundMapper.insert(po);
            insertTrace(po, "", "APPROVING", "SYSTEM", "SYSTEM", "ABNORMAL_REFUND");
            holder[0] = po;
        });
        return execute(command.tenantId(), holder[0].refundNo, "SYSTEM");
    }

    /**
     * F04：系统退款只接受异常池 {@code resolution=REFUND_PENDING} 且金额一致的申请，
     * 防止任意入口凭一段调用参数发起资金动作。
     */
    private void assertAbnormalRefundPending(SystemRefundCommand command) {
        com.pay.milipay.contracts.trade.AbnormalRefundApi api =
                abnormalRefundApiProvider == null ? null
                        : abnormalRefundApiProvider.getIfAvailable();
        if (api == null) {
            // F04：异常池契约未装配时 fail-closed——系统退款不得绕过"只接受异常池来源"的资金闸门。
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "异常池服务未装配，禁止系统退款");
        }
        var state = api.pendingRefund(command.tenantId(), command.payNo()).orElseThrow(
                () -> new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "异常单不在待退款状态，禁止系统退款"));
        if (state.channelAmountFen() == null || state.channelAmountFen() <= 0) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID,
                    "异常单渠道实收金额缺失，禁止系统退款");
        }
        if (state.channelAmountFen() != command.channelAmountFen()) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID,
                    "系统退款金额与异常单渠道实收金额不一致");
        }
    }

    @Override
    public RefundView approve(String tenantId, String refundNo, String approver) {
        final RefundOrderPO[] holder = new RefundOrderPO[1];
        transactionTemplate.executeWithoutResult(status -> {
            RefundOrderPO po = lockRefund(tenantId, refundNo);
            if (!"APPLIED".equals(po.status)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
            }
            po.status = "APPROVING";
            po.approvedBy = approver;
            updateRefund(po);
            insertTrace(po, "APPLIED", "APPROVING", "REVIEW", approver, null);
            holder[0] = po;
        });
        return toView(holder[0]);
    }

    @Override
    public RefundView execute(String tenantId, String refundNo, String executor) {
        // FIN-06：先回退该支付单的有效分账，再退本金；回退失败直接阻断退款。
        // F02：回退结果未知时保持分账单"回退中"，退款转人工（manual_required=1）且不冻结。
        if (splitReverseApi != null) {
            RefundOrderPO pre = requireRefund(tenantId, refundNo);
            if (pre.payNo != null) {
                try {
                    splitReverseApi.reverseForRefund(tenantId, pre.payNo, refundNo);
                } catch (BizException e) {
                    markManualForReversePending(tenantId, refundNo, e.getMessage());
                    throw e;
                }
            }
        }
        final RefundOrderPO[] holder = new RefundOrderPO[1];
        final TradeQueryApi.PaySnapshot[] payHolder = new TradeQueryApi.PaySnapshot[1];
        final ChannelAdapter[] adapterHolder = new ChannelAdapter[1];
        final com.pay.milipay.contracts.settle.AccountFreezeApi[] freezeHolder =
                new com.pay.milipay.contracts.settle.AccountFreezeApi[1];
        // 状态/审核人校验、冻结与状态更新全部在 refund_order 行锁内；并发 execute 只有一个能进入。
        transactionTemplate.executeWithoutResult(status -> {
            RefundOrderPO po = lockRefund(tenantId, refundNo);
            if (!"APPROVING".equals(po.status)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
            }
            // 审核/执行分离：同一自然人不得既审核又执行。
            if (po.approvedBy != null && po.approvedBy.equals(executor)) {
                throw new BizException(CommonErrorCode.NO_PERMISSION, "审核人与执行人必须分离");
            }
            TradeQueryApi.PaySnapshot pay = tradeQueryApi.find(tenantId, po.payNo)
                    .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "原单不存在"));
            ChannelAdapter adapter;
            try {
                // M08：必须用下单时那个号源的凭证，禁止用进程内全局适配器（多服务商会串号）。
                adapter = resolveAdapter(pay);
            } catch (AdapterNotReadyException e) {
                throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, e.getMessage());
            }
            if (adapter == null || !adapter.ready()) {
                throw new BizException(CommonErrorCode.ADAPTER_NOT_READY,
                        "渠道退款未配置: " + pay.channelCode());
            }
            com.pay.milipay.contracts.settle.AccountFreezeApi freezeApi =
                    freezeApiProvider == null ? null : freezeApiProvider.getIfAvailable();
            if (freezeApi == null) {
                throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "冻结服务不可用，禁止执行退款");
            }
            // FIN-01：先入账后退款。支付尚未落 PAY_IN 凭证就退款，会造成收入未记、支出已出。
            java.util.Optional<Boolean> posted = freezeApi.paymentPosted(tenantId, po.payNo);
            if (posted.isPresent() && !posted.get()) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "支付尚未入账，暂不能退款: " + po.payNo);
            }
            po.freezeRef = freezeApi.freeze(tenantId, pay.mchNo(), po.amount, po.refundNo);
            po.status = "PROCESSING";
            updateRefund(po);
            holder[0] = po;
            payHolder[0] = pay;
            adapterHolder[0] = adapter;
            freezeHolder[0] = freezeApi;
        });
        RefundOrderPO po = holder[0];
        ApplyCommand command = new ApplyCommand(tenantId, po.payNo, po.outRefundNo,
                po.amount == null ? 0 : po.amount, po.reasonCode, po.appliedBy,
                payHolder[0].channelCode());
        ChannelState state = callChannel(adapterHolder[0], command, po.refundNo,
                payHolder[0].paidAmount() > 0 ? payHolder[0].paidAmount() : payHolder[0].amount());
        RefundView result = applyChannelState(toView(po), state, payHolder[0], freezeHolder[0], command);
        return result;
    }

    /** 退款轨迹只增：记录 APPLIED/APPROVING 的操作人与来源。 */
    private void insertTrace(RefundOrderPO po, String from, String to, String source,
                             String operator, String reasonCode) {
        RefundOrderTracePO trace = new RefundOrderTracePO();
        trace.refundNo = po.refundNo;
        trace.tenantId = po.tenantId;
        trace.fromStatus = from;
        trace.toStatus = to;
        trace.source = source;
        trace.operator = operator;
        trace.reasonCode = reasonCode;
        trace.occurredAt = LocalDateTime.now();
        traceMapper.insert(trace);
    }

    /**
     * F02：分账回退未确认时把退款单标记为人工处理（状态不变、不冻结）。
     */
    private void markManualForReversePending(String tenantId, String refundNo, String reason) {
        transactionTemplate.executeWithoutResult(status -> {
            RefundOrderPO po = refundMapper.selectByRefundNo(tenantId, refundNo);
            if (po == null) {
                return;
            }
            po.manualRequired = 1;
            updateRefund(po);
            insertTrace(po, po.status, po.status, "SPLIT_REVERSE", "SYSTEM",
                    reason == null || reason.isBlank() ? "SPLIT_REVERSE_UNCONFIRMED" : reason);
        });
    }

    /** 锁定读退款单；供审核/执行在事务内做状态与审核人判定。 */
    private RefundOrderPO lockRefund(String tenantId, String refundNo) {
        if (tenantId == null || tenantId.isBlank() || refundNo == null || refundNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        RefundOrderPO po = refundMapper.selectOne(new Query<RefundOrderPO>()
                .eq("tenant_id", tenantId).eq("refund_no", refundNo).last("FOR UPDATE"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    private int updateRefund(RefundOrderPO po) {
        return refundMapper.update(po, new Update<RefundOrderPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
    }

    private int updateIdempotent(IdempotencyRecordPO po) {
        return idempotencyMapper.update(po, new Update<IdempotencyRecordPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
    }

    private RefundOrderPO requireRefund(String tenantId, String refundNo) {
        if (tenantId == null || tenantId.isBlank() || refundNo == null || refundNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        RefundOrderPO po = refundMapper.selectOne(new Query<RefundOrderPO>()
                .eq("tenant_id", tenantId).eq("refund_no", refundNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    /**
     * 30 分钟未收敛查单（04 退款三段式 / P1-8）。只对超期 PROCESSING 单查渠道；
     * 渠道给终态才推进，仍未知保持冻结并累计查询次数（由 Job 记录）。
     */
    public int queryPending(LocalDateTime cutoff) {
        List<RefundOrderPO> pending = refundMapper.selectList(new Query<RefundOrderPO>()
                .eq("status", "PROCESSING").lt("created_at", cutoff));
        com.pay.milipay.contracts.settle.AccountFreezeApi freezeApi =
                freezeApiProvider == null ? null : freezeApiProvider.getIfAvailable();
        int converged = 0;
        for (RefundOrderPO po : pending) {
            TradeQueryApi.PaySnapshot pay = tradeQueryApi.find(po.tenantId, po.payNo).orElse(null);
            if (pay == null) {
                continue;
            }
            ChannelAdapter adapter;
            try {
                adapter = resolveAdapter(pay);
            } catch (AdapterNotReadyException e) {
                log.warn("refund query adapter not ready refundNo={} reason={}",
                        po.refundNo, e.getMessage());
                continue;
            }
            if (adapter == null || !adapter.ready()) {
                continue;
            }
            ChannelState state;
            try {
                // 必须查退款单，不得用支付查询结果收敛退款（否则原支付 SUCCESS 会误消费冻结）。
                state = ChannelApiLogContext.run(
                        new ChannelApiLogContext.Meta(po.tenantId, pay.mchNo(), null,
                                po.payNo, po.refundNo, null, pay.sourceNo(),
                                po.amount, "JOB"),
                        () -> adapter.refundQuery(new ChannelAdapter.RefundQueryCommand(
                                po.tenantId, po.refundNo, po.payNo,
                                po.amount == null ? 0 : po.amount)));
            } catch (RuntimeException e) {
                log.warn("refund query failed refundNo={}", po.refundNo, e);
                continue;
            }
            // N4-P1-4：累计查询次数；仍未知达到阈值则转人工（保持冻结并告警）。
            int attempts = (po.queryCount == null ? 0 : po.queryCount) + 1;
            po.queryCount = attempts;
            po.lastQueryAt = LocalDateTime.now();
            updateRefund(po);
            if (RefundStateMachine.isTerminal(state)) {
                ApplyCommand command = new ApplyCommand(po.tenantId, po.payNo, po.outRefundNo,
                        po.amount == null ? 0 : po.amount, po.reasonCode, po.appliedBy,
                        pay.channelCode());
                applyChannelState(toView(po), state, pay, freezeApi, command);
                converged++;
            } else if (attempts >= 3 && (po.manualRequired == null || po.manualRequired == 0)) {
                po.manualRequired = 1;
                updateRefund(po);
                log.warn("refund query still unknown after {} attempts, move to manual refundNo={}",
                        attempts, po.refundNo);
            }
        }
        return converged;
    }

    public java.util.List<RefundView> list(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return refundMapper.selectList(new Query<RefundOrderPO>()
                        .eq("tenant_id", tenantId).orderByDesc("id")).stream()
                .map(this::toView).toList();
    }

    public RefundView query(String tenantId, String refundNo, String outRefundNo) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        RefundOrderPO po = refundNo != null
                ? refundMapper.selectOne(new Query<RefundOrderPO>()
                .eq("tenant_id", tenantId).eq("refund_no", refundNo).last("LIMIT 1"))
                : refundMapper.selectOne(new Query<RefundOrderPO>()
                .eq("tenant_id", tenantId).eq("out_refund_no", outRefundNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return toView(po);
    }

    private void publishRefundEvent(RefundView view, String tenantId) {
        NotifyApi api = notifyApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        String eventType = "SUCCESS".equals(view.status()) ? "refund.success"
                : "FAILED".equals(view.status()) ? "refund.failed" : "refund.processing";
        try {
            api.publish(new NotifyApi.NotifyEvent(tenantId, "REFUND", view.refundNo(), eventType,
                    writeJson(view)));
        } catch (RuntimeException e) {
            log.warn("notify publish failed refundNo={}", view.refundNo());
        }
    }

    private void persist(ApplyCommand command, RefundView view, String requestHash,
                         com.pay.milipay.contracts.settle.AccountFreezeApi freezeApi,
                         TradeQueryApi.PaySnapshot pay) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                RefundOrderPO po = new RefundOrderPO();
                po.refundNo = view.refundNo();
                po.outRefundNo = command.outRefundNo();
                po.payNo = command.payNo();
                po.tenantId = command.tenantId();
                po.amount = command.amount();
                po.refundableBefore = view.refundableBefore();
                po.refundableAfter = view.refundableAfter();
                po.reasonCode = command.reasonCode();
                po.status = "PROCESSING";
                po.appliedBy = command.appliedBy() == null ? "SYSTEM" : command.appliedBy();
                refundMapper.insert(po);

                RefundOrderTracePO trace = new RefundOrderTracePO();
                trace.refundNo = view.refundNo();
                trace.tenantId = command.tenantId();
                trace.fromStatus = "";
                trace.toStatus = "PROCESSING";
                trace.source = "SYSTEM";
                trace.reasonCode = command.reasonCode();
                trace.occurredAt = LocalDateTime.now();
                traceMapper.insert(trace);

                IdempotencyRecordPO idem = new IdempotencyRecordPO();
                idem.tenantId = command.tenantId();
                idem.idempotencyKey = command.outRefundNo();
                idem.bizType = "REFUND";
                idem.mchNo = "";
                idem.requestHash = requestHash;
                idem.responseStatus = view.status();
                idem.requestSnapshotJson = writeJson(view);
                idem.responseJson = idem.requestSnapshotJson;
                idem.expireAt = LocalDateTime.now().plusHours(24);
                idem.hitCount = 0;
                idempotencyMapper.insert(idem);

                // 冻结与落单同事务：任一步失败整体回滚，避免"单已落、钱未冻"的悬浮状态。
                if (freezeApi != null) {
                    po.freezeRef = freezeApi.freeze(command.tenantId(), pay.mchNo(),
                            command.amount(), view.refundNo());
                    updateRefund(po);
                }
            });
        } catch (org.springframework.dao.DuplicateKeyException e) {
            log.warn("duplicate refund request tenant={} outRefundNo={}", command.tenantId(),
                    command.outRefundNo());
            throw new BizException(CommonErrorCode.PAY_IDEMPOTENT_CONFLICT);
        }
    }

    private ChannelState callChannel(ChannelAdapter adapter, ApplyCommand command, String refundNo,
                                     long totalAmountFen) {
        try {
            return ChannelApiLogContext.run(
                    new ChannelApiLogContext.Meta(command.tenantId(), null, null,
                            command.payNo(), refundNo, null, null, command.amount(), "SYSTEM"),
                    () -> adapter.refund(new ChannelAdapter.RefundCommand(command.tenantId(),
                            refundNo, command.payNo(), command.amount(), totalAmountFen,
                            command.reasonCode(), tradeQueryApi == null ? null
                            : tradeQueryApi.channelOrderNoOf(command.tenantId(),
                                    command.payNo()))));
        } catch (AdapterNotReadyException e) {
            // M08：装配失败按"渠道配置错误"上报，不再落 SYSTEM_ERROR（避免被当成渠道系统故障）。
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, e.getMessage());
        } catch (RuntimeException e) {
            log.error("refund adapter failed channel={}", adapter.channelCode(), e);
            return ChannelState.UNKNOWN;
        }
    }

    /** M08：按号源装配；号源缺失或提供者未装配时回落进程内适配器（单测/本地）。 */
    private ChannelAdapter resolveAdapter(String channelCode, String sourceNo) {
        if (channelAdapterProvider != null && sourceNo != null && !sourceNo.isBlank()) {
            return channelAdapterProvider.resolveBySource(channelCode, sourceNo);
        }
        return adapters.get(channelCode);
    }

    /** P-D1：商户级装配（退款优先按台账子商户号/令牌；未知商户时回落号源级）。 */
    private ChannelAdapter resolveAdapter(TradeQueryApi.PaySnapshot pay) {
        if (pay == null) {
            return null;
        }
        if (channelAdapterProvider != null && pay.sourceNo() != null && !pay.sourceNo().isBlank()) {
            ChannelAdapter adapter = channelAdapterProvider.resolveBySource(pay.channelCode(),
                    pay.sourceNo(), pay.mchNo(), pay.tenantId());
            if (adapter != null) {
                return adapter;
            }
            // 兼容旧实现/单测桩：未覆写商户级重载时回落号源级。
            return channelAdapterProvider.resolveBySource(pay.channelCode(), pay.sourceNo());
        }
        return adapters.get(pay.channelCode());
    }

    private RefundView applyChannelState(RefundView view, ChannelState state,
                                         TradeQueryApi.PaySnapshot pay,
                                         com.pay.milipay.contracts.settle.AccountFreezeApi freezeApi,
                                         ApplyCommand command) {
        // F13：退款单查询带租户谓词，防止跨租户按 refund_no 读写。
        RefundOrderPO po = refundMapper.selectByRefundNo(command.tenantId(), view.refundNo());
        if (po == null) {
            return view;
        }
        // SYSTEM_ERROR 与 UNKNOWN 同属“渠道未给终态”：保持冻结，由 30 分钟查单收敛。
        String next = RefundStateMachine.channelStatus(state);
        transactionTemplate.executeWithoutResult(status -> {
            RefundOrderTracePO trace = new RefundOrderTracePO();
            trace.refundNo = po.refundNo;
            trace.tenantId = po.tenantId;
            trace.fromStatus = po.status;
            trace.toStatus = next;
            trace.source = "CHANNEL";
            trace.reasonCode = RefundStateMachine.reasonCode(state);
            trace.occurredAt = LocalDateTime.now();
            traceMapper.insert(trace);
            po.status = next;
            if (freezeApi != null) {
                // 三段式②/③：成功冻结转已退；失败释放；未知保持冻结（不盲释放）
                if (RefundStateMachine.succeeded(next)) {
                    freezeApi.settle(command.tenantId(), pay.mchNo(), command.amount(), po.refundNo);
                } else if (RefundStateMachine.failed(next)) {
                    freezeApi.release(command.tenantId(), pay.mchNo(), command.amount(), po.refundNo);
                }
            }
            if (RefundStateMachine.succeeded(next)) {
                po.finishedAt = LocalDateTime.now();
                // §9.4 手续费退还：费率快照未随 TradeQueryApi 暴露时按 0 计并留痕，
                // 不允许静默省略（TODO：契约补费率快照后按费率与规则计算）。
                if (po.feeRefund == null) {
                    po.feeRefund = 0L;
                    insertTrace(po, next, next, "SYSTEM", "SYSTEM", "FEE_RULE_MISSING");
                }
                po.refundableAfter = (po.refundableAfter == null ? 0 : po.refundableAfter);
                // 渠道已退款，全额判定不能再抛业务异常回滚账务；缺 paid_amount 时按下单金额兜底。
                long paid = pay.paidAmount() > 0 ? pay.paidAmount() : pay.amount();
                boolean full = occupiedAmount(command.tenantId(), pay.payNo()) >= paid;
                tradeQueryApi.markRefunded(po.tenantId, po.payNo, full);
            }
            updateRefund(po);
            // 幂等响应与状态推进同一事务，避免“状态已变、幂等快照仍旧”的裂缝。
            updateIdem(command.tenantId(), command.outRefundNo(), toView(po));
            // FIN-10：退款事件与终态同事务落 outbox，事务回滚则事件一起消失，不会提前对外宣告。
            publishRefundEvent(toView(po), command.tenantId());
        });
        return toView(po);
    }

    /**
     * §9.4 失败后重试：渠道决定新单号/原单号。
     *
     * <p>微信（W09）与支付宝（A12）均要求重试沿用原退款单号，否则会被判重复退款或
     * 产生第二笔退款；因此重试复用 {@code refundNo}，由适配器按渠道拼装原单号。
     * 其他渠道默认沿用原单号，若渠道明确要求新单号，在本方法扩展
     * {@code ChannelRefundRetryPolicy} 即可，不改退款金额与基数。</p>
     */
    @Override
    public RefundView retry(String tenantId, String refundNo, String operator) {
        if (isBlank(tenantId) || isBlank(refundNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        final RefundOrderPO[] holder = new RefundOrderPO[1];
        transactionTemplate.executeWithoutResult(status -> {
            RefundOrderPO po = lockRefund(tenantId, refundNo);
            if (!RefundStateMachine.failed(po.status)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "仅 FAILED 退款单可重试，当前: " + po.status);
            }
            // 重试仍复用原退款单号（渠道幂等键），不新建退款单、不改变可退基数。
            po.retryCount = (po.retryCount == null ? 0 : po.retryCount) + 1;
            po.status = "APPROVING";
            po.manualRequired = 0;
            // 执行人与审核人分离：重试由系统审批身份代为复核，避免把同一操作人同时当审核人。
            po.approvedBy = isBlank(operator) || "SYSTEM".equalsIgnoreCase(operator)
                    ? "SYSTEM_RETRY_APPROVER" : "SYSTEM_RETRY_APPROVER";
            updateRefund(po);
            insertTrace(po, "FAILED", "APPROVING", "RETRY", operator, "CHANNEL_ORIG_NO");
            holder[0] = po;
        });
        log.info("refund retry refundNo={} retryCount={} policy=CHANNEL_ORIG_NO",
                holder[0].refundNo, holder[0].retryCount);
        return execute(tenantId, refundNo, isBlank(operator) ? "SYSTEM" : operator);
    }

    /** 渠道重试单号规则（微信/支付宝：原单号；未知渠道按原单号，最保守）。 */
    // 说明：具体规则由适配器按 channelCode 实现，本服务只负责复用同一退款单号。

    @Override
    public com.pay.milipay.common.api.PageResult<RefundView> page(String tenantId, String status,
                                                                  String payNo, int page,
                                                                  int pageSize) {
        if (isBlank(tenantId)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "缺少租户，拒绝跨租户查询");
        }
        return pageInternal(tenantId, status, payNo, null, null, null, page, pageSize);
    }

    @Override
    public com.pay.milipay.common.api.PageResult<RefundView> pagePlatform(
            String tenantId, String status, String payNo, String refundNo,
            LocalDateTime from, LocalDateTime to, int page, int pageSize) {
        return pageInternal(tenantId, status, payNo, refundNo, from, to, page, pageSize);
    }

    private com.pay.milipay.common.api.PageResult<RefundView> pageInternal(
            String tenantId, String status, String payNo, String refundNo,
            LocalDateTime from, LocalDateTime to, int page, int pageSize) {
        int current = Math.max(1, page);
        int size = pageSize < 1 ? com.pay.milipay.common.api.PageResult.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, com.pay.milipay.common.api.PageResult.MAX_PAGE_SIZE);
        Query<RefundOrderPO> query = new Query<>();
        if (!isBlank(tenantId)) query.eq("tenant_id", tenantId);
        if (!isBlank(status)) query.eq("status", status);
        if (!isBlank(payNo)) query.eq("pay_no", payNo);
        if (!isBlank(refundNo)) query.eq("refund_no", refundNo);
        if (from != null) query.ge("created_at", from);
        if (to != null) query.lt("created_at", to);
        Long total = refundMapper.selectCount(query);
        query.orderByDesc("created_at", "id")
                .last("LIMIT " + size + " OFFSET " + (long) (current - 1) * size);
        List<RefundView> list = refundMapper.selectList(query).stream().map(this::toView).toList();
        return com.pay.milipay.common.api.PageResult.of(list, total == null ? 0 : total,
                (long) current * size < (total == null ? 0 : total));
    }

    /** §9.8：是否存在未结拒付/争议（status 非终态）。 */
    private boolean hasOpenChargeback(String tenantId, String payNo) {
        if (chargebackCaseRepository == null || isBlank(tenantId) || isBlank(payNo)) {
            return false;
        }
        Long count = chargebackCaseRepository.selectCount(new Query<
                        com.pay.milipay.reverse.repository.model.ChargebackCasePO>()
                .eq("tenant_id", tenantId)
                .eq("pay_no", payNo)
                .notIn("status", List.of("CLOSED", "RESOLVED", "CANCELLED")));
        return count != null && count > 0;
    }

    private long occupiedAmount(String tenantId, String payNo) {
        // F13：租户谓词下推到 SQL，避免跨租户读取退款行。
        return refundMapper.sumOccupiedByPayNo(tenantId, payNo);
    }

    /**
     * V-15：退款基数以实付金额（paid_amount）为准，不用下单金额 amount。
     * 历史成功单已由 V46 回填；仍缺失说明数据异常，资金动作 fail-closed。
     */
    private static long paidAmountOf(TradeQueryApi.PaySnapshot pay) {
        long paid = pay.paidAmount();
        if (paid <= 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "原单实付金额缺失，禁止退款");
        }
        return paid;
    }

    private Optional<IdempotencyRecordPO> findIdem(String tenantId, String key) {
        // 退款无商户维度：mch_no 固定 ''，与 V52 唯一键 (tenant, mch_no, key) 对齐。
        return Optional.ofNullable(idempotencyMapper.selectOne(new Query<IdempotencyRecordPO>()
                .eq("tenant_id", tenantId).eq("mch_no", "").eq("idempotency_key", key)
                .last("LIMIT 1")));
    }

    private void bump(IdempotencyRecordPO po) {
        po.hitCount = (po.hitCount == null ? 0 : po.hitCount) + 1;
        updateIdempotent(po);
    }

    private void updateIdem(String tenantId, String key, RefundView view) {
        if (key == null || key.isBlank()) {
            return;
        }
        IdempotencyRecordPO po = idempotencyMapper.selectOne(new Query<IdempotencyRecordPO>()
                .eq("tenant_id", tenantId).eq("idempotency_key", key).last("LIMIT 1"));
        if (po != null) {
            po.responseStatus = view.status();
            po.responseJson = writeJson(view);
            updateIdempotent(po);
        }
    }

    private RefundView readView(IdempotencyRecordPO idem, ApplyCommand command) {
        try {
            return objectMapper.readValue(idem.responseJson, RefundView.class);
        } catch (Exception e) {
            return query(command.tenantId(), null, command.outRefundNo());
        }
    }

    private RefundView toView(RefundOrderPO po) {
        var display = com.pay.milipay.contracts.dict.BillStatusDisplay.refund(po.status,
                po.manualRequired != null && po.manualRequired == 1);
        return new RefundView(po.refundNo, po.outRefundNo, po.payNo, po.amount == null ? 0 : po.amount,
                po.refundableBefore == null ? 0 : po.refundableBefore, po.refundableAfter,
                po.status, po.channelRefundNo, display.label(), display.group());
    }

    private String requestHash(ApplyCommand command) {
        return sha256(String.join("|", command.tenantId(), command.payNo(), command.outRefundNo(),
                Long.toString(command.amount()), command.reasonCode() == null ? "" : command.reasonCode()));
    }

    private void validate(ApplyCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.payNo())
                || isBlank(command.outRefundNo()) || command.amount() <= 0) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("json encode failed", e);
        }
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
