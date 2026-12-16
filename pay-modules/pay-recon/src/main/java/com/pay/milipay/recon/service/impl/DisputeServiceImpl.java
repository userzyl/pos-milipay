package com.pay.milipay.recon.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.recon.repository.ReconDisputeCaseRepository;
import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.repository.model.ReconDisputeCasePO;
import com.pay.milipay.recon.service.AdjustService;
import com.pay.milipay.recon.service.DisputeService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * S08 争议案件实现：建案（24h 首响截止）→冻结（先冻）→举证（后证）→裁定（再定）。
 *
 * <p>资金动作交由契约/既有链路：冻结/释放用 {@code AccountFreezeApi}（幂等键
 * DP-FZ/DP-RL:{caseNo}），判输时生成调账扣款单（{@code AdjustService}，仍走双人复核），
 * 本服务不直接改账。契约未装配时资金动作显式拒绝（fail-closed）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class DisputeServiceImpl implements DisputeService {

    private static final Logger log = LoggerFactory.getLogger(DisputeServiceImpl.class);
    private static final Set<String> CASE_TYPES =
            Set.of("COMPLAINT", "CHARGEBACK", "FREEZE", "REGULATOR");

    private final ReconDisputeCaseRepository mapper;
    private final AdjustService adjustService;

    @Autowired(required = false)
    private ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi> freezeApiProvider;

    @Autowired(required = false)
    private ObjectProvider<com.pay.milipay.contracts.trade.TradeQueryApi> tradeQueryApiProvider;

    public DisputeServiceImpl(ReconDisputeCaseRepository mapper, AdjustService adjustService) {
        this.mapper = mapper;
        this.adjustService = adjustService;
    }

    @Override
    public ReconDisputeCasePO create(CreateCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.payNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户与支付单号必填");
        }
        String caseType = command.caseType() == null ? "COMPLAINT"
                : command.caseType().toUpperCase(Locale.ROOT);
        if (!CASE_TYPES.contains(caseType)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "案件类型只能是 COMPLAINT/CHARGEBACK/FREEZE/REGULATOR");
        }
        // 同一支付单不得重复建未结案（防重复冻结）
        ReconDisputeCasePO open = mapper.selectOne(new Query<ReconDisputeCasePO>()
                .eq("tenant_id", command.tenantId()).eq("pay_no", command.payNo())
                .in("status", "OPEN", "HANDLING").last("LIMIT 1"));
        if (open != null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "该支付单已有未结争议案件: " + open.caseNo);
        }
        ReconDisputeCasePO po = new ReconDisputeCasePO();
        po.caseNo = "DC" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = command.tenantId();
        po.caseType = caseType;
        po.payNo = command.payNo();
        po.sourceRef = command.sourceRef();
        po.frozenAmount = 0L;
        po.status = "OPEN";
        // §9.8：首响截止 24 小时
        po.firstRespDeadline = LocalDateTime.now().plusHours(24);
        mapper.insert(po);
        return po;
    }

    @Override
    public ReconDisputeCasePO freeze(FreezeCommand command) {
        ReconDisputeCasePO po = requireOpen(command.tenantId(), command.caseNo());
        if (po.frozenAmount != null && po.frozenAmount > 0) {
            return po; // 幂等：已冻结不重复冻
        }
        long amount = command.amountFen();
        if (amount <= 0) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "冻结金额必须大于 0");
        }
        String mchNo = isBlank(command.mchNo()) ? resolveMchNo(po) : command.mchNo();
        if (isBlank(mchNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "无法确定争议冻结的商户号");
        }
        com.pay.milipay.contracts.settle.AccountFreezeApi api = freezeApiProvider == null
                ? null : freezeApiProvider.getIfAvailable();
        if (api == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "账户冻结服务未装配，禁止争议冻结");
        }
        api.freeze(po.tenantId, mchNo, amount, "DP-FZ:" + po.caseNo);
        po.frozenAmount = amount;
        po.status = "HANDLING";
        mapper.updateById(po);
        return po;
    }

    @Override
    public ReconDisputeCasePO evidence(EvidenceCommand command) {
        ReconDisputeCasePO po = requireOpen(command.tenantId(), command.caseNo());
        if (isBlank(command.evidenceRef())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "举证材料引用必填");
        }
        po.evidenceRef = command.evidenceRef();
        po.firstRespAt = LocalDateTime.now();
        po.status = "HANDLING";
        mapper.updateById(po);
        return po;
    }

    @Override
    public ReconDisputeCasePO adjudicate(AdjudicateCommand command) {
        ReconDisputeCasePO po = requireOpen(command.tenantId(), command.caseNo());
        long frozen = po.frozenAmount == null ? 0L : po.frozenAmount;
        if (command.win()) {
            // 赢：释放冻结（幂等键 DP-RL:{caseNo}）
            if (frozen > 0) {
                com.pay.milipay.contracts.settle.AccountFreezeApi api = freezeApiProvider == null
                        ? null : freezeApiProvider.getIfAvailable();
                if (api == null) {
                    throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                            "账户服务未装配，禁止争议释放");
                }
                String mchNo = resolveMchNo(po);
                if (isBlank(mchNo)) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING, "无法确定争议释放的商户号");
                }
                api.release(po.tenantId, mchNo, frozen, "DP-RL:" + po.caseNo);
            }
            po.releasedAmount = frozen;
            po.deductedAmount = 0L;
        } else {
            // 输：生成调账扣款单（OUT），由既有双人复核链路执行，不在此直接扣钱
            if (frozen > 0) {
                adjustService.create(po.tenantId, "DISPUTE", po.caseNo, "OUT", frozen,
                        "DISPUTE_LOST", command.operator());
            }
            po.deductedAmount = frozen;
            po.releasedAmount = 0L;
        }
        po.status = "CLOSED";
        po.conclusion = command.conclusion();
        po.closedAt = LocalDateTime.now();
        mapper.updateById(po);
        log.info("dispute adjudicated caseNo={} win={} frozen={}", po.caseNo, command.win(), frozen);
        return po;
    }

    @Override
    public ReconDisputeCasePO find(String tenantId, String caseNo) {
        return mapper.selectOne(new Query<ReconDisputeCasePO>()
                .eq("tenant_id", tenantId).eq("case_no", caseNo).last("LIMIT 1"));
    }

    @Override
    public List<ReconDisputeCasePO> list(String tenantId, String status) {
        Query<ReconDisputeCasePO> q = new Query<ReconDisputeCasePO>().eq("tenant_id", tenantId);
        if (!isBlank(status)) {
            q.eq("status", status);
        }
        return mapper.selectList(q.orderByDesc("id"));
    }

    private ReconDisputeCasePO requireOpen(String tenantId, String caseNo) {
        if (isBlank(tenantId) || isBlank(caseNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ReconDisputeCasePO po = find(tenantId, caseNo);
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "争议案件不存在: " + caseNo);
        }
        if (!"OPEN".equals(po.status) && !"HANDLING".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "争议案件已结案: " + po.status);
        }
        return po;
    }

    private String resolveMchNo(ReconDisputeCasePO po) {
        com.pay.milipay.contracts.trade.TradeQueryApi api = tradeQueryApiProvider == null
                ? null : tradeQueryApiProvider.getIfAvailable();
        if (api == null) {
            return null;
        }
        return api.find(po.tenantId, po.payNo).map(com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot::mchNo)
                .orElse(null);
    }

    private static boolean isBlank(String v) {
        return v == null || v.isBlank();
    }
}
