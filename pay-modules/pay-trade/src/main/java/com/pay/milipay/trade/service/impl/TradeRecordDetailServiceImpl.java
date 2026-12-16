package com.pay.milipay.trade.service.impl;

import com.pay.milipay.trade.controller.dto.TradeOrderVo;
import com.pay.milipay.trade.repository.AbnormalOrderRepository;
import com.pay.milipay.trade.repository.CallbackRecordRepository;
import com.pay.milipay.trade.repository.OrderAttributionSnapshotRepository;
import com.pay.milipay.trade.repository.PayOrderTraceRepository;
import com.pay.milipay.trade.repository.Query;
import com.pay.milipay.trade.repository.model.AbnormalOrderPO;
import com.pay.milipay.trade.repository.model.CallbackRecordPO;
import com.pay.milipay.trade.repository.model.OrderAttributionSnapshotPO;
import com.pay.milipay.trade.repository.model.PayOrderTracePO;
import com.pay.milipay.trade.service.TradeOrderService;
import com.pay.milipay.trade.service.TradeRecordDetailService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** §9.9.5 交易详情一屏：只读聚合，不改任何状态。 */
@Service
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class TradeRecordDetailServiceImpl implements TradeRecordDetailService {

    private final TradeOrderService tradeOrderService;
    private final PayOrderTraceRepository traceRepository;
    private final CallbackRecordRepository callbackRepository;
    private final AbnormalOrderRepository abnormalRepository;
    private final OrderAttributionSnapshotRepository attributionRepository;

    public TradeRecordDetailServiceImpl(TradeOrderService tradeOrderService,
                                        PayOrderTraceRepository traceRepository,
                                        CallbackRecordRepository callbackRepository,
                                        AbnormalOrderRepository abnormalRepository,
                                        OrderAttributionSnapshotRepository attributionRepository) {
        this.tradeOrderService = tradeOrderService;
        this.traceRepository = traceRepository;
        this.callbackRepository = callbackRepository;
        this.abnormalRepository = abnormalRepository;
        this.attributionRepository = attributionRepository;
    }

    @Override
    public Map<String, Object> detail(String tenantId, String payNo) {
        TradeOrderVo order = TradeOrderVo.of(tradeOrderService.query(
                new TradeOrderService.QueryCommand(tenantId, payNo, null)));
        List<PayOrderTracePO> traces = traceRepository.selectList(new Query<PayOrderTracePO>()
                .eq("tenant_id", tenantId).eq("pay_no", payNo).orderByAsc("occurred_at", "id"));
        List<CallbackRecordPO> callbacks = callbackRepository.selectList(
                new Query<CallbackRecordPO>().eq("pay_no", payNo).orderByDesc("id"));
        List<AbnormalOrderPO> abnormals = abnormalRepository.selectList(
                new Query<AbnormalOrderPO>().eq("tenant_id", tenantId).eq("pay_no", payNo)
                        .orderByDesc("id"));
        OrderAttributionSnapshotPO attribution = attributionRepository.selectOne(
                new Query<OrderAttributionSnapshotPO>().eq("pay_no", payNo).last("LIMIT 1"));
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("order", order);
        view.put("traces", traces);
        view.put("callbacks", callbacks);
        view.put("abnormals", abnormals);
        view.put("attribution", attribution);
        return view;
    }
}
