package com.pay.milipay.reverse.service.impl;

import com.pay.milipay.contracts.reverse.ReverseQueryApi;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.reverse.repository.DisputeCaseRepository;
import com.pay.milipay.reverse.repository.Query;
import com.pay.milipay.reverse.repository.RefundOrderRepository;
import com.pay.milipay.reverse.repository.model.DisputeCasePO;
import com.pay.milipay.reverse.repository.model.RefundOrderPO;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 退款/争议只读契约实现（P0-14 注销闸2/闸5）。
 *
 * <p>退款单与争议单都没有商户列：商户维度经支付单归属反查
 * （{@link TradeQueryApi#find}），查不到归属时<b>不计数</b>——宁可多拦租户级，
 * 也不能把别人的单算到当前商户头上。商户维度依赖支付服务，未装配即抛错，
 * 由闸门侧按 fail-closed 处理。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.reverse", name = "enabled", havingValue = "true")
public class ReverseGateQueryServiceImpl implements ReverseQueryApi {

    /**
     * 未收敛退款（渠道已受理、平台未拿到终态）。
     *
     * <p>退款单未知态按 {@link com.pay.milipay.reverse.domain.statemachine.RefundState}
     * 约定收敛为 {@code PROCESSING}，由查单收敛；APPLIED/APPROVING 是渠道侧受理前的
     * 平台内状态，不构成渠道侧在途，不入号源停用闸门（商户口径的
     * {@link #countUnsettledRefunds} 仍含这两态）。</p>
     */
    private static final List<String> UNSETTLED_REFUND = List.of("APPLIED", "APPROVING", "PROCESSING");
    /** S01：号源维度在途退款（PROCESSING 含未知态）。 */
    private static final List<String> UNFINISHED_REFUND = List.of("PROCESSING");
    /** 未结争议。 */
    private static final List<String> OPEN_DISPUTE = List.of("OPEN", "HANDLING");

    private final RefundOrderRepository refundRepository;
    private final DisputeCaseRepository disputeRepository;
    private final ObjectProvider<TradeQueryApi> tradeApiProvider;

    @Autowired
    public ReverseGateQueryServiceImpl(RefundOrderRepository refundRepository,
                                       DisputeCaseRepository disputeRepository,
                                       ObjectProvider<TradeQueryApi> tradeApiProvider) {
        this.refundRepository = refundRepository;
        this.disputeRepository = disputeRepository;
        this.tradeApiProvider = tradeApiProvider;
    }

    @Override
    public long countUnsettledRefunds(String tenantId, String mchNo) {
        if (isBlank(tenantId)) {
            return 0L;
        }
        List<RefundOrderPO> rows = refundRepository.selectList(new Query<RefundOrderPO>()
                .eq("tenant_id", tenantId)
                .in("status", UNSETTLED_REFUND));
        if (isBlank(mchNo)) {
            return rows.size();
        }
        TradeQueryApi trade = requireTradeApi();
        long count = 0L;
        for (RefundOrderPO row : rows) {
            if (belongsTo(trade, tenantId, row.payNo, mchNo)) {
                count++;
            }
        }
        return count;
    }

    /**
     * S01 前置：按号源统计未收敛退款（PROCESSING，含未知态）。
     *
     * <p>{@code refund_order} 无 {@code source_no} 列，最小实现按
     * {@link TradeQueryApi#findByPayNo} 用 {@code pay_no} 反查原单
     * {@code pay_order.source_id} 关联，不改表结构；查不到原单归属的行不计数。
     * {@code ownerTenantId} 为号源归属租户，仅作语义，不参与谓词。</p>
     */
    @Override
    public long countUnfinishedRefundsBySource(String ownerTenantId, String sourceNo) {
        if (isBlank(sourceNo)) {
            return 0L;
        }
        List<RefundOrderPO> rows = refundRepository.selectList(new Query<RefundOrderPO>()
                .in("status", UNFINISHED_REFUND));
        if (rows == null || rows.isEmpty()) {
            return 0L;
        }
        TradeQueryApi trade = requireTradeApi("号源维度未收敛退款");
        long count = 0L;
        for (RefundOrderPO row : rows) {
            if (belongsSource(trade, row.payNo, sourceNo)) {
                count++;
            }
        }
        return count;
    }

    private boolean belongsSource(TradeQueryApi trade, String payNo, String sourceNo) {
        if (payNo == null || payNo.isBlank()) {
            return false;
        }
        return trade.findByPayNo(payNo)
                .map(snapshot -> sourceNo.equals(snapshot.sourceNo()))
                .orElse(false);
    }

    @Override
    public long countOpenDisputes(String tenantId, String mchNo) {
        if (isBlank(tenantId)) {
            return 0L;
        }
        List<DisputeCasePO> rows = disputeRepository.selectList(new Query<DisputeCasePO>()
                .eq("tenant_id", tenantId)
                .in("status", OPEN_DISPUTE));
        if (isBlank(mchNo)) {
            return rows.size();
        }
        TradeQueryApi trade = requireTradeApi();
        long count = 0L;
        for (DisputeCasePO row : rows) {
            if (belongsTo(trade, tenantId, row.payNo, mchNo)) {
                count++;
            }
        }
        return count;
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
        return requireTradeApi("商户维度归属反查");
    }

    private TradeQueryApi requireTradeApi(String dimension) {
        TradeQueryApi api = tradeApiProvider.getIfAvailable();
        if (api == null) {
            throw new IllegalStateException("支付查询服务未装配，无法按" + dimension + "口径统计");
        }
        return api;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
