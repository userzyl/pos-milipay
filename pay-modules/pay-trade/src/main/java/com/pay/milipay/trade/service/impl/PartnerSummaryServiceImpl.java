package com.pay.milipay.trade.service.impl;

import com.pay.milipay.contracts.trade.PartnerSummaryApi;
import com.pay.milipay.trade.repository.AbnormalOrderRepository;
import com.pay.milipay.trade.repository.PayOrderRepository;
import com.pay.milipay.trade.repository.Query;
import com.pay.milipay.trade.repository.model.AbnormalOrderPO;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 服务商首页聚合实现：只读 pay_order/abnormal_order，显式 tenant + mch_no 谓词。 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class PartnerSummaryServiceImpl implements PartnerSummaryApi {

    private final PayOrderRepository orderRepository;
    private final AbnormalOrderRepository abnormalRepository;

    public PartnerSummaryServiceImpl(PayOrderRepository orderRepository,
                                     AbnormalOrderRepository abnormalRepository) {
        this.orderRepository = orderRepository;
        this.abnormalRepository = abnormalRepository;
    }

    @Override
    public TradeSummary summarize(String tenantId, Collection<String> mchNos,
                                  LocalDateTime fromInclusive, LocalDateTime toExclusive) {
        if (tenantId == null || tenantId.isBlank() || mchNos == null || mchNos.isEmpty()) {
            return new TradeSummary(0, 0, 0);
        }
        List<PayOrderPO> orders = orderRepository.selectList(new Query<PayOrderPO>()
                .eq("tenant_id", tenantId)
                .in("mch_no", mchNos)
                // 账期归属按支付成功时刻 paid_at（DDL 明确），不再用 created_at。
                .ge("paid_at", fromInclusive)
                .lt("paid_at", toExclusive));
        long amount = 0;
        long successCount = 0;
        List<String> payNos = new java.util.ArrayList<>();
        for (PayOrderPO order : orders) {
            if ("SUCCESS".equals(order.status) || "PARTIAL_REFUNDED".equals(order.status)
                    || "REFUNDED".equals(order.status)) {
                amount += order.amount == null ? 0 : order.amount;
                successCount++;
                // 异常只取同月已支付/成功订单的 pay_no，失败/关闭单不进入异常统计。
                if (order.payNo != null) {
                    payNos.add(order.payNo);
                }
            }
        }
        long abnormal = 0;
        if (!payNos.isEmpty()) {
            abnormal = abnormalRepository.selectCount(new Query<AbnormalOrderPO>()
                    .eq("tenant_id", tenantId)
                    .in("pay_no", payNos)
                    .in("status", List.of("OPEN", "HANDLING")));
        }
        return new TradeSummary(amount, successCount, abnormal);
    }
}
