package com.pay.milipay.trade.service.impl;

import com.pay.milipay.contracts.trade.AbnormalRefundApi;
import com.pay.milipay.trade.repository.AbnormalOrderRepository;
import com.pay.milipay.trade.repository.model.AbnormalOrderPO;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * F04：异常单系统退款前置校验实现。
 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class AbnormalRefundApiImpl implements AbnormalRefundApi {

    private final AbnormalOrderRepository orderRepository;

    public AbnormalRefundApiImpl(AbnormalOrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Override
    public Optional<AbnormalRefundState> pendingRefund(String tenantId, String payNo) {
        if (tenantId == null || tenantId.isBlank() || payNo == null || payNo.isBlank()) {
            return Optional.empty();
        }
        AbnormalOrderPO po = orderRepository.selectPendingRefund(tenantId, payNo);
        if (po == null) {
            return Optional.empty();
        }
        return Optional.of(new AbnormalRefundState(po.tenantId, po.payNo, po.poolType,
                po.resolution, po.channelAmount));
    }
}
