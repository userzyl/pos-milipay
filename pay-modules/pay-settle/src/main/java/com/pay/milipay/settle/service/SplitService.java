package com.pay.milipay.settle.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.settle.entity.SplitOrderPO;
import com.pay.milipay.settle.entity.SplitReceiverPO;
import com.pay.milipay.settle.mapper.SplitOrderMapper;
import com.pay.milipay.settle.mapper.SplitReceiverMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 分账（P2-10 核心）：合计必须等于申请总额且不超过支付金额；接收方必须 AUTHORIZED；
 * 单接收方金额不得超过 min(渠道/商户授权/风控上限)。
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SplitService {

    private final SplitOrderMapper orderMapper;
    private final SplitReceiverMapper receiverMapper;
    private final TradeQueryApi tradeQueryApi;
    private final TransactionTemplate transactionTemplate;
    private final java.util.Map<String, com.pay.milipay.adapters.spi.ChannelAdapter> adapters;

    public SplitService(SplitOrderMapper orderMapper, SplitReceiverMapper receiverMapper,
                        TradeQueryApi tradeQueryApi, TransactionTemplate transactionTemplate,
                        java.util.List<com.pay.milipay.adapters.spi.ChannelAdapter> adapterList) {
        this.orderMapper = orderMapper;
        this.receiverMapper = receiverMapper;
        this.tradeQueryApi = tradeQueryApi;
        this.transactionTemplate = transactionTemplate;
        java.util.Map<String, com.pay.milipay.adapters.spi.ChannelAdapter> map = new java.util.LinkedHashMap<>();
        adapterList.forEach(a -> map.put(a.channelCode(), a));
        this.adapters = java.util.Map.copyOf(map);
    }

    public record Share(String receiverNo, long amountFen, Integer ratioBp) {
    }

    /** 分账回退：仅允许 PROCESSING/SUCCESS；记录原因，不改历史金额。 */
    public SplitOrderPO reverse(String tenantId, String splitNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "回退原因必填");
        }
        SplitOrderPO po = orderMapper.selectOne(new QueryWrapper<SplitOrderPO>()
                .eq("tenant_id", tenantId).eq("split_no", splitNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"PROCESSING".equals(po.status) && !"SUCCESS".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot pay = tradeQueryApi.find(tenantId, po.payNo)
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        com.pay.milipay.adapters.spi.ChannelAdapter adapter = adapters.get(pay.channelCode());
        if (adapter == null || !adapter.ready()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, "渠道分账回退未配置");
        }
        com.pay.milipay.kernel.channel.ChannelState state = adapter.splitReverse(
                new com.pay.milipay.adapters.spi.ChannelAdapter.SplitCommand(tenantId, splitNo,
                        po.payNo, po.receiverNo, po.amount));
        if (state == com.pay.milipay.kernel.channel.ChannelState.FAILED) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "渠道回退失败");
        }
        po.status = "REVERSED";
        po.reversedRef = reason;
        po.finishedAt = LocalDateTime.now();
        orderMapper.updateById(po);
        return po;
    }

    public List<SplitOrderPO> apply(String tenantId, String payNo, String outSplitNo,
                                    List<Share> shares) {
        if (shares == null || shares.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TradeQueryApi.PaySnapshot pay = tradeQueryApi.find(tenantId, payNo)
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        long total = shares.stream().mapToLong(Share::amountFen).sum();
        if (total <= 0 || total > (pay.paidAmount() > 0 ? pay.paidAmount() : pay.amount())) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "分账合计超过支付金额");
        }
        for (Share share : shares) {
            SplitReceiverPO receiver = receiverMapper.selectOne(new QueryWrapper<SplitReceiverPO>()
                    .eq("tenant_id", tenantId).eq("receiver_no", share.receiverNo()).last("LIMIT 1"));
            if (receiver == null || !"AUTHORIZED".equals(receiver.authStatus)
                    || !"ACTIVE".equals(receiver.status)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "接收方未授权");
            }
            int cap = receiver.effectiveCapBp == null ? 0 : receiver.effectiveCapBp;
            long max = (pay.paidAmount() > 0 ? pay.paidAmount() : pay.amount()) * cap / 10000;
            if (share.amountFen() > max) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "超过分账上限");
            }
        }
        com.pay.milipay.adapters.spi.ChannelAdapter adapter = adapters.get(pay.channelCode());
        if (adapter == null || !adapter.ready()) {
            throw new BizException(CommonErrorCode.ADAPTER_NOT_READY, "渠道分账未配置");
        }
        String batch = outSplitNo == null ? "SP" + System.currentTimeMillis() : outSplitNo;
        return transactionTemplate.execute(status -> shares.stream().map(share -> {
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
            com.pay.milipay.kernel.channel.ChannelState state = adapter.split(
                    new com.pay.milipay.adapters.spi.ChannelAdapter.SplitCommand(tenantId,
                            po.splitNo, payNo, share.receiverNo(), share.amountFen()));
            if (state == com.pay.milipay.kernel.channel.ChannelState.FAILED) {
                po.status = "FAILED";
                orderMapper.updateById(po);
            }
            return po;
        }).toList());
    }
}
