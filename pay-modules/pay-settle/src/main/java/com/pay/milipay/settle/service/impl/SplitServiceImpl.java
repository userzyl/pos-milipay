package com.pay.milipay.settle.service.impl;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.channel.ChannelAdapterProviderApi;
import com.pay.milipay.contracts.risk.RiskLevelApi;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.kernel.money.Rounding;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.SplitOrderRepository;
import com.pay.milipay.settle.repository.SplitReceiverRepository;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.model.SplitOrderPO;
import com.pay.milipay.settle.repository.model.SplitReceiverPO;
import com.pay.milipay.settle.service.SplitService;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 分账服务实现：按份额生成分账单并经渠道适配器发起分账，支持分账回退。
 *
 * <p>渠道装配优先按"支付下单时的那个号源"解析（{@link ChannelAdapterProviderApi}），
 * 未装配 provider 时回落进程内全局适配器表。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SplitServiceImpl implements SplitService {

    private final SplitOrderRepository orderMapper;
    private final SplitReceiverRepository receiverMapper;
    private final TradeQueryApi tradeQueryApi;
    private final TransactionTemplate transactionTemplate;
    private final Map<String, ChannelAdapter> adapters;
    /** §12.3 / B-19：高风险禁止新增接收方。可为 null（未装配风控时按放行处理，不伪造拒绝）。 */
    private final RiskLevelApi riskLevelApi;

    /** M08：发往渠道的分账/回退必须按"下单时那个号源"装配；未装配时回落进程内全局适配器。 */
    @Autowired(required = false)
    private ChannelAdapterProviderApi channelAdapterProvider;

    /** T-03：分账重试专用查询/状态更新（SQL 在 XML，避免条件构造）。 */
    @Autowired(required = false)
    private com.pay.milipay.settle.mapper.SplitOrderMapper splitJobMapper;

    /** §10.2 禁入接收方：制裁/PEP/名单筛查；未装配（单测）时跳过。 */
    @Autowired(required = false)
    private com.pay.milipay.contracts.risk.SanctionsScreeningApi sanctionsScreeningApi;

    /** §15.6.1 资金操作日志（分账/回退）；未装配/写失败降级，不阻断。 */
    @Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public SplitServiceImpl(SplitOrderRepository orderMapper, SplitReceiverRepository receiverMapper,
                            TradeQueryApi tradeQueryApi, TransactionTemplate transactionTemplate,
                            List<ChannelAdapter> adapterList) {
        this(orderMapper, receiverMapper, tradeQueryApi, transactionTemplate, adapterList, null);
    }

    @Autowired
    public SplitServiceImpl(SplitOrderRepository orderMapper, SplitReceiverRepository receiverMapper,
                            TradeQueryApi tradeQueryApi, TransactionTemplate transactionTemplate,
                            List<ChannelAdapter> adapterList,
                            @Autowired(required = false) RiskLevelApi riskLevelApi) {
        this.orderMapper = orderMapper;
        this.receiverMapper = receiverMapper;
        this.tradeQueryApi = tradeQueryApi;
        this.transactionTemplate = transactionTemplate;
        this.riskLevelApi = riskLevelApi;
        Map<String, ChannelAdapter> map = new LinkedHashMap<>();
        adapterList.forEach(a -> map.put(a.channelCode(), a));
        this.adapters = Map.copyOf(map);
    }

    @Override
    public SplitOrderPO reverse(String tenantId, String splitNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "回退原因必填");
        }
        SplitOrderPO po = orderMapper.selectOne(new Query<SplitOrderPO>()
                .eq("tenant_id", tenantId).eq("split_no", splitNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"PROCESSING".equals(po.status) && !"SUCCESS".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        TradeQueryApi.PaySnapshot pay = tradeQueryApi.find(tenantId, po.payNo)
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        ChannelAdapter adapter = resolveAdapter(pay);
        if (adapter == null || !adapter.ready()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, "渠道分账回退未配置");
        }
        ChannelState state = adapter.splitReverse(
                new ChannelAdapter.SplitCommand(tenantId, splitNo, po.payNo, po.receiverNo, po.amount));
        if (state == ChannelState.FAILED) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "渠道回退失败");
        }
        if (state != ChannelState.SUCCESS) {
            // F02 / 裁决 2：未知或处理中不得当成功——不改 status，只标记"回退中"，
            // 退款链路据此转人工（仅当渠道明确 SUCCESS 才置 REVERSED）。
            po.reversePending = 1;
            po.reverseChannelStatus = state.name();
            po.reverseAttempts = (po.reverseAttempts == null ? 0 : po.reverseAttempts) + 1;
            orderMapper.update(po, new Update<SplitOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "分账回退未确认，退款转人工");
        }
        po.status = "REVERSED";
        po.reversePending = 0;
        po.reverseChannelStatus = ChannelState.SUCCESS.name();
        po.reversedRef = reason;
        po.finishedAt = LocalDateTime.now();
        orderMapper.update(po, new Update<SplitOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        opLog(tenantId, "SPLIT_REVERSE", splitNo,
                "{\"splitNo\":\"" + splitNo + "\",\"payNo\":\"" + po.payNo + "\",\"amount\":"
                        + (po.amount == null ? 0 : po.amount) + ",\"status\":\"REVERSED\"}");
        return po;
    }

    @Override
    public List<SplitOrderPO> apply(String tenantId, String payNo, String outSplitNo,
                                    List<SplitService.Share> shares) {
        if (shares == null || shares.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TradeQueryApi.PaySnapshot pay = tradeQueryApi.find(tenantId, payNo)
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        long total = shares.stream().mapToLong(SplitService.Share::amountFen).sum();
        if (total <= 0 || total > (pay.paidAmount() > 0 ? pay.paidAmount() : pay.amount())) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "分账合计超过支付金额");
        }
        // §12.3 / B-19：高风险"禁止新增接收方"——只拦新增，存量关系照常（不拦已有分账）
        assertNoNewReceiverForHighRisk(tenantId, pay.mchNo(), shares);
        java.util.Map<String, SplitReceiverPO> personalReceivers = new java.util.LinkedHashMap<>();
        for (SplitService.Share share : shares) {
            SplitReceiverPO receiver = receiverMapper.selectOne(new Query<SplitReceiverPO>()
                    .eq("tenant_id", tenantId).eq("receiver_no", share.receiverNo()).last("LIMIT 1"));
            if (receiver == null || !"AUTHORIZED".equals(receiver.authStatus)
                    || !"ACTIVE".equals(receiver.status)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "接收方未授权");
            }
            int cap = minCap(receiver.channelCapBp, receiver.merchantCapBp,
                    receiver.riskCapBp, receiver.effectiveCapBp);
            long max = Rounding.DOWN.apply((pay.paidAmount() > 0 ? pay.paidAmount() : pay.amount()) * (long) cap, 10000L);
            if (share.amountFen() > max) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "超过分账上限");
            }
            // §10.2 个人接收方：实名/人脸/代扣/年度累计上限/同自然人归并/禁入校验。
            if ("PERSON".equalsIgnoreCase(receiver.receiverType)) {
                assertPersonalReceiver(tenantId, receiver, share.amountFen());
                personalReceivers.put(receiver.receiverNo, receiver);
            }
        }
        ChannelAdapter adapter = resolveAdapter(pay);
        if (adapter == null || !adapter.ready()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, "渠道分账未配置");
        }
        String batch = outSplitNo == null ? "SP" + System.currentTimeMillis() : outSplitNo;
        List<SplitOrderPO> applied = transactionTemplate.execute(
                status -> applyShares(shares, batch, payNo, tenantId, adapter, personalReceivers));
        opLog(tenantId, "SPLIT_APPLY", batch,
                "{\"batchNo\":\"" + batch + "\",\"payNo\":\"" + payNo + "\",\"amount\":" + total
                        + ",\"shareCount\":" + shares.size() + "}");
        return applied;
    }

    /**
     * T-03 分账执行/重试：先查渠道，只有明确失败才重发；未知/处理中保持原状。
     *
     * <p>幂等：重发使用原 splitNo，渠道按商户分账单号去重；本方法不新建分账单、
     * 不改接收方年度累计，避免一次重试变成两笔分账。</p>
     */
    @Override
    public SplitOrderPO retry(String tenantId, String splitNo) {
        if (tenantId == null || tenantId.isBlank() || splitNo == null || splitNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (splitJobMapper == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "分账重试查询未装配");
        }
        SplitOrderPO po = splitJobMapper.selectBySplitNo(tenantId, splitNo);
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"FAILED".equals(po.status) && !"PROCESSING".equals(po.status)) {
            return po;
        }
        TradeQueryApi.PaySnapshot pay = tradeQueryApi.find(tenantId, po.payNo)
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        ChannelAdapter adapter = resolveAdapter(pay);
        if (adapter == null || !adapter.ready()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, "渠道分账未配置");
        }
        ChannelAdapter.SplitCommand command = new ChannelAdapter.SplitCommand(
                tenantId, po.splitNo, po.payNo, po.receiverNo, po.amount == null ? 0L : po.amount);
        ChannelState queried = adapter.splitQuery(command);
        if (queried == ChannelState.SUCCESS) {
            updateRetryStatus(po, "SUCCESS");
            return po;
        }
        if (queried.keepsProcessing()) {
            // 渠道未给明确失败，不得重发；保持 PROCESSING 等下一轮或人工。
            return po;
        }
        ChannelState resent = adapter.split(command);
        if (resent == ChannelState.SUCCESS) {
            updateRetryStatus(po, "SUCCESS");
        } else if (resent == ChannelState.FAILED) {
            updateRetryStatus(po, "FAILED");
        }
        // 其它状态保持原状（未知不伪造成功）
        return po;
    }

    private void updateRetryStatus(SplitOrderPO po, String status) {
        splitJobMapper.updateStatus(po.id, po.tenantId, status, LocalDateTime.now());
        po.status = status;
    }

    /**
     * §10.2 个人接收方准入与限额：
     * <ul>
     *   <li>实名 + 本人银行卡 + 人脸核身 + 代扣代缴，缺一不可；</li>
     *   <li>同一自然人多个收款账户视为同一接收方，按身份证掩码合计判定年度上限；</li>
     *   <li>黑名单/制裁/停用/未审核一律拒绝（禁入接收方），不得以商户要求为例外；</li>
     *   <li>分账必须能追溯到关联交易（本方法由 payNo 驱动，支付单存在即具备业务真实性）。</li>
     * </ul>
     */
    private void assertPersonalReceiver(String tenantId, SplitReceiverPO receiver, long amountFen) {
        if (receiver.faceVerified == null || receiver.faceVerified != 1) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "个人接收方未完成人脸核身，禁止分账: " + receiver.receiverNo);
        }
        if (receiver.idCardNoMask == null || receiver.idCardNoMask.isBlank()
                || receiver.bankCardNoMask == null || receiver.bankCardNoMask.isBlank()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "个人接收方实名或本人银行卡缺失，禁止分账: " + receiver.receiverNo);
        }
        if (receiver.taxWithholdType == null || receiver.taxWithholdType.isBlank()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "个人接收方未配置代扣代缴类型，禁止分账: " + receiver.receiverNo);
        }
        if (receiver.annualCapFen == null || receiver.annualCapFen <= 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "个人接收方未设置年度累计上限，禁止分账: " + receiver.receiverNo);
        }
        // 禁入接收方：制裁/PEP/名单命中或筛查失败一律拒绝（不得以商户要求为例外）。
        if (sanctionsScreeningApi != null) {
            com.pay.milipay.contracts.risk.SanctionsScreeningApi.Result screening =
                    sanctionsScreeningApi.screen(
                            new com.pay.milipay.contracts.risk.SanctionsScreeningApi.Query(
                                    receiver.receiverName, receiver.idCardNoMask, "PERSON"));
            if (screening == null
                    || screening.status() == com.pay.milipay.contracts.risk.SanctionsScreeningApi.Status.FAILED
                    || screening.status() == com.pay.milipay.contracts.risk.SanctionsScreeningApi.Status.HIT) {
                throw new BizException(CommonErrorCode.RISK_REJECTED,
                        "个人接收方名单筛查未通过，禁止分账: " + receiver.receiverNo);
            }
        }
        // 同自然人多个收款账户归并：按身份证掩码聚合，不得换卡绕过。
        List<SplitReceiverPO> samePerson = receiverMapper.selectList(new Query<SplitReceiverPO>()
                .eq("tenant_id", tenantId)
                .eq("id_card_no_mask", receiver.idCardNoMask));
        long used = samePerson.stream().mapToLong(r -> r.yearSplitTotalFen == null ? 0L
                : r.yearSplitTotalFen).sum();
        if (used + amountFen > receiver.annualCapFen) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED,
                    "个人接收方年度累计分账超限，需转个体工商户或企业主体: "
                            + receiver.receiverNo);
        }
    }

    /** 分账落单后累计个人接收方年度分账金额（同自然人共享上限）。 */
    private void accumulatePersonal(SplitReceiverPO receiver, long amountFen) {
        long used = receiver.yearSplitTotalFen == null ? 0L : receiver.yearSplitTotalFen;
        receiverMapper.update(null, new Update<SplitReceiverPO>()
                .set("year_split_total_fen", used + amountFen)
                .eq("tenant_id", receiver.tenantId)
                .eq("receiver_no", receiver.receiverNo));
    }

    private ChannelAdapter resolveAdapter(TradeQueryApi.PaySnapshot pay) {
        if (channelAdapterProvider != null && pay.sourceNo() != null
                && !pay.sourceNo().isBlank()) {
            try {
                return channelAdapterProvider.resolveBySource(pay.channelCode(), pay.sourceNo());
            } catch (AdapterNotReadyException e) {
                throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, e.getMessage());
            }
        }
        return adapters.get(pay.channelCode());
    }

    /**
     * §12.3 / B-19：高风险禁止<b>新增</b>分账接收方，存量关系不变。
     *
     * <p>判定"新增"的依据是 {@code split_receiver} 是否已有该接收方记录：
     * 已有记录视为存量关系（允许继续分账），无记录视为新增（高风险拒绝）。
     * 只拦新增是本条与"禁止分账"的关键区别——文档第 2972 行写的是"禁止新增接收方"，
     * 不是"禁止分账"。</p>
     *
     * <p>风控未装配或查询失败时<b>不伪造拒绝</b>（避免风控故障即全站不能分账），
     * 但会在高风险判定上 fail-closed（{@code allowNewReceiver=false}）。</p>
     */
    private void assertNoNewReceiverForHighRisk(String tenantId, String mchNo,
                                                List<SplitService.Share> shares) {
        if (riskLevelApi == null || mchNo == null || mchNo.isBlank()) {
            return;
        }
        RiskLevelApi.Linkage linkage;
        try {
            linkage = riskLevelApi.linkageOf(tenantId, mchNo);
        } catch (RuntimeException e) {
            // 风控不可用时不阻断分账（风控不阻塞履约）；等级缺省由下游限额与复核兜底
            return;
        }
        if (linkage == null || linkage.allowNewReceiver()) {
            return;
        }
        for (SplitService.Share share : shares) {
            SplitReceiverPO existing = receiverMapper.selectOne(new Query<SplitReceiverPO>()
                    .eq("tenant_id", tenantId).eq("receiver_no", share.receiverNo())
                    .last("LIMIT 1"));
            if (existing == null) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "高风险商户禁止新增分账接收方: " + share.receiverNo());
            }
        }
    }

    /**
     * 事务内逐份额落分账单并发起渠道分账。
     */
    private List<SplitOrderPO> applyShares(List<SplitService.Share> shares, String batch,
                                           String payNo, String tenantId, ChannelAdapter adapter,
                                           Map<String, SplitReceiverPO> personalReceivers) {
        return shares.stream().map(share -> {
            SplitOrderPO po = new SplitOrderPO();
            po.splitNo = "SP" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
            po.outSplitNo = batch + "-" + share.receiverNo();
            po.payNo = payNo;
            po.tenantId = tenantId;
            po.receiverNo = share.receiverNo();
            po.amount = share.amountFen();
            po.ratioBp = share.ratioBp();
            po.status = "PROCESSING";
            po.appliedAt = LocalDateTime.now();
            orderMapper.insert(po);
            ChannelState state = adapter.split(new ChannelAdapter.SplitCommand(
                    tenantId, po.splitNo, payNo, share.receiverNo(), share.amountFen()));
            if (state == ChannelState.FAILED) {
                po.status = "FAILED";
                orderMapper.update(po, new Update<SplitOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
            } else {
                // §10.2：已受理/成功即计入个人年度累计（失败不计）。
                SplitReceiverPO personal = personalReceivers == null ? null
                        : personalReceivers.get(share.receiverNo());
                if (personal != null) {
                    accumulatePersonal(personal, share.amountFen());
                    personal.yearSplitTotalFen = (personal.yearSplitTotalFen == null ? 0L
                            : personal.yearSplitTotalFen) + share.amountFen();
                }
            }
            return po;
        }).toList();
    }

    /**
     * 四道授权上限取最小。任一授权缺失（null）即视为上限 0：
     * 没有授权不等于没有限制，绝不能用渠道上限兜底（§10.2 L2723 / P0-04）。
     */
    private static int minCap(Integer... values) {
        int cap = Integer.MAX_VALUE;
        for (Integer value : values) {
            if (value == null) {
                return 0;
            }
            cap = Math.min(cap, value);
        }
        return cap == Integer.MAX_VALUE ? 0 : Math.max(0, cap);
    }

    /** §15.6.1 资金操作日志：分账/回退写 op_log（module=SPLIT）；失败降级不阻断。 */
    private void opLog(String tenantId, String action, String targetRef, String afterJson) {
        if (logWriteApiProvider == null) {
            return;
        }
        com.pay.milipay.contracts.govern.LogWriteApi api = logWriteApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            api.appendOpLog(new com.pay.milipay.contracts.govern.LogWriteApi.OpLogEntry(
                    tenantId, "SYSTEM", "SPLIT", action, targetRef, null, afterJson,
                    com.pay.milipay.common.trace.TraceContext.traceId()));
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(SplitServiceImpl.class)
                    .warn("split op log write failed action={} target={}", action, targetRef, e);
        }
    }
}
