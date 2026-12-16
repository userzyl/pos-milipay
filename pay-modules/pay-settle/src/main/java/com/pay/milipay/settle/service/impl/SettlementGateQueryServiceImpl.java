package com.pay.milipay.settle.service.impl;

import com.pay.milipay.contracts.settle.SettleApi;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.ProfitBillRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.SettleOrderRepository;
import com.pay.milipay.settle.repository.SplitOrderRepository;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.repository.model.ProfitBillPO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.repository.model.SplitOrderPO;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 结算域只读闸门计数（P0-14 注销闸3/4/6）。
 *
 * <p>口径说明：
 * <ul>
 *   <li>分账：PROCESSING 为未结；商户维度经支付单归属反查；</li>
 *   <li>分润：profit_bill PENDING 为未发放。分润单按服务商/租户记账，没有商户列，
 *       商户注销时按租户级统计（fail-closed，宁可多拦）；</li>
 *   <li>财务：payout_order DRAFT/REVIEWED/SUBMITTED 为未结（可按商户收窄）；
 *       settle_order 已 CONFIRMED 但没有任何 PAID 划付也算未结。不能按
 *       "settle_order 非终态"计数——它只有 CALCULATED/CONFIRMED，会永久拦截注销。</li>
 * </ul></p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = {"enabled"}, havingValue = "true")
public class SettlementGateQueryServiceImpl implements SettleApi {

    private static final List<String> UNSETTLED_PAYOUT =
            List.of("DRAFT", "REVIEWED", "SUBMITTED");
    private static final List<String> PAID = List.of("PAID");

    private final SplitOrderRepository splitRepository;
    private final ProfitBillRepository profitBillRepository;
    private final PayoutOrderRepository payoutRepository;
    private final SettleOrderRepository settleRepository;
    private final ObjectProvider<TradeQueryApi> tradeApiProvider;

    @Autowired
    public SettlementGateQueryServiceImpl(SplitOrderRepository splitRepository,
                                          ProfitBillRepository profitBillRepository,
                                          PayoutOrderRepository payoutRepository,
                                          SettleOrderRepository settleRepository,
                                          ObjectProvider<TradeQueryApi> tradeApiProvider) {
        this.splitRepository = splitRepository;
        this.profitBillRepository = profitBillRepository;
        this.payoutRepository = payoutRepository;
        this.settleRepository = settleRepository;
        this.tradeApiProvider = tradeApiProvider;
    }

    @Override
    public long countUnsettledSplits(String tenantId, String mchNo) {
        if (isBlank(tenantId)) {
            return 0L;
        }
        List<SplitOrderPO> rows = splitRepository.selectList(new Query<SplitOrderPO>()
                .eq("tenant_id", tenantId)
                .eq("status", "PROCESSING"));
        if (isBlank(mchNo)) {
            return rows.size();
        }
        TradeQueryApi trade = requireTradeApi();
        long count = 0L;
        for (SplitOrderPO row : rows) {
            if (belongsTo(trade, tenantId, row.payNo, mchNo)) {
                count++;
            }
        }
        return count;
    }

    @Override
    public long countUnpaidProfit(String tenantId, String mchNo) {
        if (isBlank(tenantId)) {
            return 0L;
        }
        // 分润单没有商户列：商户注销也按租户级统计，宁多拦不漏放
        Long count = profitBillRepository.selectCount(new Query<ProfitBillPO>()
                .eq("tenant_id", tenantId)
                .eq("status", "PENDING"));
        return count == null ? 0L : count;
    }

    @Override
    public long countUnsettledFinance(String tenantId, String mchNo) {
        if (isBlank(tenantId)) {
            return 0L;
        }
        Query<PayoutOrderPO> payoutQuery = new Query<PayoutOrderPO>()
                .eq("tenant_id", tenantId)
                .in("status", UNSETTLED_PAYOUT);
        if (!isBlank(mchNo)) {
            payoutQuery.eq("mch_no", mchNo);
        }
        Long unsettledPayout = payoutRepository.selectCount(payoutQuery);

        // 已确认结算但没有已支付划付：钱还没出去，算未结财务事项（租户级）
        List<SettleOrderPO> confirmed = settleRepository.selectList(new Query<SettleOrderPO>()
                .eq("tenant_id", tenantId)
                .eq("status", "CONFIRMED"));
        long withoutPaidPayout = 0L;
        for (SettleOrderPO settle : confirmed) {
            Long paid = payoutRepository.selectCount(new Query<PayoutOrderPO>()
                    .eq("tenant_id", tenantId)
                    .eq("settle_no", settle.settleNo)
                    .in("status", PAID));
            if (paid == null || paid == 0L) {
                withoutPaidPayout++;
            }
        }
        return (unsettledPayout == null ? 0L : unsettledPayout) + withoutPaidPayout;
    }

    private boolean belongsTo(TradeQueryApi trade, String tenantId, String payNo, String mchNo) {
        if (payNo == null || payNo.isBlank()) {
            return false;
        }
        return trade.find(tenantId, payNo)
                .map(snapshot -> mchNo.equals(snapshot.mchNo()))
                .orElse(false);
    }

    private TradeQueryApi requireTradeApi() {
        TradeQueryApi api = tradeApiProvider.getIfAvailable();
        if (api == null) {
            throw new IllegalStateException("支付查询服务未装配，无法按商户口径统计");
        }
        return api;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
