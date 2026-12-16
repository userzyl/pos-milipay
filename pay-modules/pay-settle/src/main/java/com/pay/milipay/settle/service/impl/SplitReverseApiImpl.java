package com.pay.milipay.settle.service.impl;

import com.pay.milipay.contracts.settle.SplitReverseApi;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.SplitOrderRepository;
import com.pay.milipay.settle.repository.model.SplitOrderPO;
import com.pay.milipay.settle.service.SplitService;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 分账回退契约实现（FIN-06）：退款前回退该支付单的有效分账。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SplitReverseApiImpl implements SplitReverseApi {

    private final SplitOrderRepository orderMapper;
    private final SplitService splitService;

    /** F02 / S11：回退结果查询所需（号源装配 + 交易快照）；未装配时 poll 返回 0 并告警。 */
    @Autowired(required = false)
    private ObjectProvider<com.pay.milipay.contracts.trade.TradeQueryApi> tradeQueryApiProvider;

    @Autowired(required = false)
    private ObjectProvider<com.pay.milipay.contracts.channel.ChannelAdapterProviderApi> adapterProvider;

    public SplitReverseApiImpl(SplitOrderRepository orderMapper, SplitService splitService) {
        this.orderMapper = orderMapper;
        this.splitService = splitService;
    }

    @Override
    public List<SplitRef> activeByPayNo(String tenantId, String payNo) {
        if (tenantId == null || payNo == null) {
            return List.of();
        }
        return orderMapper.selectList(new Query<SplitOrderPO>()
                        .eq("tenant_id", tenantId).eq("pay_no", payNo)
                        .in("status", List.of("PROCESSING", "SUCCESS"))).stream()
                .map(po -> new SplitRef(po.splitNo, po.payNo, po.status,
                        po.amount == null ? 0L : po.amount))
                .toList();
    }

    @Override
    public int reverseForRefund(String tenantId, String payNo, String refundNo) {
        List<SplitRef> active = activeByPayNo(tenantId, payNo);
        for (SplitRef split : active) {
            splitService.reverse(tenantId, split.splitNo(), "REFUND:" + refundNo);
        }
        return active.size();
    }

    /**
     * F02：回退结果查询。渠道回退查询接口（S11 / W17）尚未接入，返回 0 并由人工重试；
     * 该方法保留稳定契约，接渠道后在此逐条查询并清理 {@code reverse_pending}。
     */
    @Override
    public int pollReversePending(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return 0;
        }
        List<SplitOrderPO> pending = orderMapper.selectList(new Query<SplitOrderPO>()
                .eq("tenant_id", tenantId).eq("reverse_pending", 1));
        if (pending.isEmpty()) {
            return 0;
        }
        com.pay.milipay.contracts.trade.TradeQueryApi trade = tradeQueryApiProvider == null
                ? null : tradeQueryApiProvider.getIfAvailable();
        com.pay.milipay.contracts.channel.ChannelAdapterProviderApi adapters = adapterProvider == null
                ? null : adapterProvider.getIfAvailable();
        if (trade == null || adapters == null) {
            org.slf4j.LoggerFactory.getLogger(SplitReverseApiImpl.class)
                    .warn("split reverse poll skipped (providers missing): tenant={} count={}",
                            tenantId, pending.size());
            return 0;
        }
        int resolved = 0;
        for (SplitOrderPO split : pending) {
            try {
                java.util.Optional<com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot> pay =
                        trade.find(tenantId, split.payNo);
                if (pay.isEmpty() || pay.get().sourceNo() == null) {
                    continue;
                }
                com.pay.milipay.adapters.spi.ChannelAdapter adapter = adapters.resolveBySource(
                        pay.get().channelCode(), pay.get().sourceNo());
                com.pay.milipay.kernel.channel.ChannelState state = adapter.splitReverseQuery(
                        new com.pay.milipay.adapters.spi.ChannelAdapter.SplitCommand(tenantId,
                                split.splitNo, split.payNo, null,
                                split.amount == null ? 0L : split.amount));
                split.reverseAttempts = split.reverseAttempts == null ? 1 : split.reverseAttempts + 1;
                split.reverseChannelStatus = state.name();
                if (state == com.pay.milipay.kernel.channel.ChannelState.SUCCESS) {
                    // F02：仅渠道确认成功才置 REVERSED 并清 reverse_pending
                    split.status = "REVERSED";
                    split.reversePending = 0;
                    resolved++;
                }
                orderMapper.updateById(split);
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(SplitReverseApiImpl.class)
                        .warn("split reverse poll failed split={} err={}",
                                split.splitNo, e.getMessage());
            }
        }
        return resolved;
    }
}
