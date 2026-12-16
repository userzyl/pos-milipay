package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.recon.ReconApi;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.settle.AccountFreezeApi;
import com.pay.milipay.settle.domain.SettlementTiming;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.SettleOrderRepository;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.DailyBalancePatrolService;
import com.pay.milipay.settle.service.LedgerService;
import com.pay.milipay.settle.service.SettleDerivationService;
import com.pay.milipay.settle.service.SettleService;
import com.pay.milipay.settle.service.TailDiffService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 结算单服务实现：出单前的风控/对账/账务三前置校验，生成 CALCULATED 结算单并冻结应结金额。
 *
 * <p>派生入口（{@code deriveAndCalculate*}）委托 {@link SettleDerivationService} 取数；
 * 测试直接构造时派生服务可为 null，走显式金额 {@link #calculate(CalculateCommand)}。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleServiceImpl implements SettleService {

    private final SettleOrderRepository settleMapper;
    private final LedgerService ledgerService;
    private final ObjectProvider<RiskApi> riskApiProvider;
    private final ObjectProvider<ReconApi> reconApiProvider;
    private final ObjectProvider<AccountFreezeApi> freezeApiProvider;
    private final TransactionTemplate transactionTemplate;

    /** FIN-02：入口派生服务；测试直接构造时为 null，走显式金额 calculate。 */
    @Autowired(required = false)
    private SettleDerivationService derivationService;

    /** V105（§10.5 日终重分配）：派生前冲销上一日 5901 挂账；测试直接构造时为 null 跳过。 */
    @Autowired(required = false)
    private TailDiffService tailDiffService;

    /** §10.1 每日余额巡检：不平衡当日禁止结算；未装配（单测）时跳过。 */
    @Autowired(required = false)
    private DailyBalancePatrolService dailyBalancePatrolService;

    /** §15.6.1 资金操作日志（LogWriteApi 契约）；未装配/写失败降级，不阻断结算。 */
    @Autowired(required = false)
    private ObjectProvider<com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    @Value("${pay.settle.min-amount-fen:10000}")
    private long minAmountFen = 10000L;

    public SettleServiceImpl(SettleOrderRepository settleMapper, ObjectProvider<RiskApi> riskApiProvider) {
        this(settleMapper, null, riskApiProvider, null, null, null);
    }

    public SettleServiceImpl(SettleOrderRepository settleMapper, LedgerService ledgerService,
                             ObjectProvider<RiskApi> riskApiProvider, ObjectProvider<ReconApi> reconApiProvider) {
        this(settleMapper, ledgerService, riskApiProvider, reconApiProvider, null, null);
    }

    @Autowired
    public SettleServiceImpl(SettleOrderRepository settleMapper, LedgerService ledgerService,
                             ObjectProvider<RiskApi> riskApiProvider, ObjectProvider<ReconApi> reconApiProvider,
                             ObjectProvider<AccountFreezeApi> freezeApiProvider,
                             TransactionTemplate transactionTemplate) {
        this.settleMapper = settleMapper;
        this.ledgerService = ledgerService;
        this.riskApiProvider = riskApiProvider;
        this.reconApiProvider = reconApiProvider;
        this.freezeApiProvider = freezeApiProvider;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public SettleOrderPO calculate(SettleService.CalculateCommand command) {
        if (command == null || command.tenantId() == null || command.period() == null || command.cycle() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (command.mchNo() == null || command.mchNo().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "结算必须指定商户，无法确定安全作用域");
        }
        RiskApi risk = riskApiProvider == null ? null : riskApiProvider.getIfAvailable();
        if (risk == null) {
            throw new BizException(CommonErrorCode.RISK_REJECTED, "风控服务不可用，禁止生成结算单");
        }
        if (risk.underLegalHold(new RiskApi.HoldScope(command.tenantId(), command.mchNo(), null, null))) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "司法保全中，禁止生成结算单");
        }
        assertSettlementReadiness(command);
        long net = command.gross() - command.fee() - command.refundAmt() - command.splitAmt()
                - command.penaltyAndArrears();
        if (command.gross() < 0 || command.fee() < 0 || command.refundAmt() < 0 || command.splitAmt() < 0
                || command.penaltyAndArrears() < 0 || net < 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "结算金额非法或为负");
        }
        SettleOrderPO existing = settleMapper.selectOne(new Query<SettleOrderPO>()
                .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo())
                .eq("period", command.period()).eq("cycle", command.cycle()).last("LIMIT 1"));
        if (existing != null) {
            return existing;
        }
        SettleOrderPO po = new SettleOrderPO();
        po.settleNo = "SO" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = command.tenantId();
        po.mchNo = command.mchNo();
        po.period = command.period();
        po.cycle = command.cycle();
        po.gross = command.gross();
        po.fee = command.fee();
        po.refundAmt = command.refundAmt();
        po.splitAmount = command.splitAmt();
        po.penaltyAndArrears = command.penaltyAndArrears();
        po.net = net;
        po.status = "CALCULATED";
        po.calcAt = LocalDateTime.now();
        AccountFreezeApi freeze = freezeApiProvider == null ? null : freezeApiProvider.getIfAvailable();
        if (freeze == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "账务冻结服务不可用，禁止生成结算单");
        }
        Runnable persist = () -> {
            settleMapper.insert(po);
            freeze.freeze(command.tenantId(), command.mchNo(), net, po.settleNo);
        };
        if (transactionTemplate != null) {
            transactionTemplate.executeWithoutResult(status -> persist.run());
        } else {
            persist.run();
        }
        opLog(command.tenantId(), "SYSTEM", "SETTLE_CREATE", po.settleNo,
                "{\"settleNo\":\"" + po.settleNo + "\",\"mchNo\":\"" + command.mchNo()
                        + "\",\"period\":\"" + command.period() + "\",\"net\":" + net
                        + ",\"status\":\"CALCULATED\"}");
        return po;
    }

    private void assertSettlementReadiness(SettleService.CalculateCommand command) {
        ReconApi recon = reconApiProvider == null ? null : reconApiProvider.getIfAvailable();
        if (recon == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "对账服务不可用，禁止生成结算单");
        }
        ReconApi.SettlementReadiness readiness = recon.settlementReadiness(
                command.tenantId(), command.period(), command.channelCode());
        if (readiness == null || !readiness.ready()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "结算三前置未通过：" + (readiness == null ? "对账状态未知" : readiness.reason()));
        }
        if (ledgerService == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "账务服务不可用，禁止生成结算单");
        }
        ledgerService.assertBalanceIdentity(command.tenantId());
        // §10.1：每日巡检不成立（期初+入账−出账−冻结≠期末）当日禁止结算。
        if (dailyBalancePatrolService != null) {
            dailyBalancePatrolService.assertSettlementDayHealthy(command.tenantId(),
                    command.period());
        }
    }

    @Override
    public SettleOrderPO deriveAndCalculate(String tenantId, String period, String cycle,
                                            String mchNo, String channelCode) {
        if (derivationService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "结算派生服务不可用");
        }
        // V105（§10.5 日终重分配）：派生前先冲销上一日 5901 挂账（幂等键按业务日期），
        // 尾差经应付商户结算款随本轮派生重新分配；冲销后 5901 不为零则"不平即失败"。
        if (tailDiffService != null) {
            tailDiffService.carryForward(tenantId, period);
        }
        SettleDerivationService.Derived d = derivationService.derive(tenantId, mchNo, period);
        long net = d.gross() - d.fee() - d.refundAmt() - d.splitAmt() - d.penaltyAndArrears();
        if (net < minAmountFen) {
            throw new BizException(CommonErrorCode.AMOUNT_INVALID,
                    "低于最低结算额: net=" + net + " min=" + minAmountFen);
        }
        return calculate(new SettleService.CalculateCommand(tenantId, period, cycle,
                d.gross(), d.fee(), d.refundAmt(), d.splitAmt(), d.penaltyAndArrears(),
                mchNo, channelCode));
    }

    /**
     * §10.3：D1 与 T+1 取较晚者后再出结算单。
     *
     * <p>顺序很关键：先算时点再派生金额——若先派生后判时点，会出现"金额已算好但不能出单"，
     * 调用方容易误用那个金额。同时"未完成对账不得出结算单"在这一层就拦掉，
     * 不依赖 {@code settlementReadiness} 是否恰好也覆盖到。</p>
     */
    @Override
    public SettleOrderPO deriveAndCalculateByTiming(String tenantId, String period, String cycle,
                                                    String mchNo, String channelCode,
                                                    LocalDate tradeDate, LocalDate today) {
        ReconApi recon = reconApiProvider == null ? null : reconApiProvider.getIfAvailable();
        if (recon == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "对账服务不可用，禁止生成结算单");
        }
        LocalDate reconCompleted = recon.reconCompletedDate(tenantId, period, channelCode);
        LocalDate effective = SettlementTiming.effectiveSettleDate(tradeDate, reconCompleted);
        SettlementTiming.assertReached(effective, today);
        return deriveAndCalculate(tenantId, period, cycle, mchNo, channelCode);
    }

    @Override
    public LocalDate lastTradeDate(String tenantId, String period) {
        return lastTradeDate(tenantId, null, period);
    }

    @Override
    public LocalDate lastTradeDate(String tenantId, String mchNo, String period) {
        if (derivationService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "结算派生服务不可用");
        }
        return derivationService.lastTradeDate(tenantId, mchNo, period);
    }

    @Override
    public List<Map<String, Object>> unassignedEntries(String tenantId, String period) {
        if (derivationService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "结算派生服务不可用");
        }
        return derivationService.unassigned(tenantId, period);
    }

    public SettleOrderPO confirm(String tenantId, String settleNo, String confirmedBy) {
        SettleOrderPO po = require(tenantId, settleNo);
        if (!"CALCULATED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        po.status = "CONFIRMED";
        po.confirmedBy = confirmedBy;
        settleMapper.update(po, new Update<SettleOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        opLog(tenantId, confirmedBy, "SETTLE_CONFIRM", settleNo,
                "{\"settleNo\":\"" + settleNo + "\",\"net\":" + po.net
                        + ",\"from\":\"CALCULATED\",\"to\":\"CONFIRMED\"}");
        return po;
    }

    @Override
    public SettleOrderPO require(String tenantId, String settleNo) {
        SettleOrderPO po = settleMapper.selectOne(new Query<SettleOrderPO>()
                .eq("tenant_id", tenantId).eq("settle_no", settleNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    /** §15.6.1 资金操作日志：结算生成/复核留痕（单号、金额、状态 before/after）。 */
    private void opLog(String tenantId, String operator, String action, String targetRef,
                       String afterJson) {
        if (logWriteApiProvider == null) {
            return;
        }
        com.pay.milipay.contracts.govern.LogWriteApi api = logWriteApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            api.appendOpLog(new com.pay.milipay.contracts.govern.LogWriteApi.OpLogEntry(
                    tenantId, operator, "SETTLE", action, targetRef, null, afterJson,
                    com.pay.milipay.common.trace.TraceContext.traceId()));
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(SettleServiceImpl.class)
                    .warn("settle op log write failed action={} target={}", action, targetRef, e);
        }
    }
}
