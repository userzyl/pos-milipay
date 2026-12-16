package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.error.ErrorCode;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.recon.ReconApi;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.settle.AccountFreezeApi;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.PayoutService;
import com.pay.milipay.settle.service.SettleService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 划付服务实现：划付单 DRAFT → REVIEWED（双人复核）→ SUBMITTED（在途）→ PAID/REJECTED 状态机。
 *
 * <p>资金动作全部经 {@link AccountFreezeApi}（在途/冻结三段式）并与状态更新同事务；
 * 提交前置风控司法保全校验与对账差异清零；置已划付须回单核对通过（P1-15），
 * 退票转人工并落告警（P1-16）；失败重试 3 次转人工（§10.3 / V105）。</p>
 */
@Service
@ConditionalOnProperty(prefix="pay.settle", name={"enabled"}, havingValue="true")
public class PayoutServiceImpl implements PayoutService {
    private static final Logger log = LoggerFactory.getLogger(PayoutServiceImpl.class);

    /** P1-16：退票转人工告警规则码（幂等键一半，对象为 payoutNo）。 */
    public static final String RULE_RETURNED_MANUAL = "PAYOUT_RETURNED_MANUAL";

    /** V105（§10.3：失败重试 3 次转人工）：重试耗尽告警规则码（幂等键一半，对象为 payoutNo）。 */
    public static final String RULE_RETRY_EXHAUSTED = "PAYOUT_RETRY_EXHAUSTED";

    /** §10.7：回单七要素比对不一致。 */
    public static final String RULE_RECEIPT_MISMATCH = "PAYOUT_RECEIPT_MISMATCH";

    /** §10.7：同一指令重复出账（疑似重复付款）。 */
    public static final String RULE_DUPLICATE_PAYMENT = "PAYOUT_DUPLICATE_PAYMENT";

    /** §10.3：划付失败重试上限；failCount<3 可重新提交重试，≥3 转人工。 */
    public static final int MAX_RETRY = 3;

    private final PayoutOrderRepository payoutMapper;
    private final SettleService settleService;
    private final ObjectProvider<RiskApi> riskApiProvider;
    private final ObjectProvider<ReconApi> reconApiProvider;
    private final ObjectProvider<MerchantQueryApi> merchantApiProvider;
    private final ObjectProvider<AccountFreezeApi> freezeApiProvider;
    private final TransactionTemplate transactionTemplate;

    /** S07：回单核对仓储；未装配（单测）时返回未支持。 */
    @Autowired(required = false)
    private com.pay.milipay.settle.repository.PayoutReceiptRepository payoutReceiptRepository;

    /** P1-16：退票转人工告警契约（pay-govern 实现，进程未装配时降级为日志）。 */
    @Autowired(required = false)
    private ObjectProvider<AlertApi> alertApiProvider;

    /** S09 接线：操作日志写入（pay-govern 实现，未装配/写失败降级不阻断）。 */
    @Autowired(required = false)
    private ObjectProvider<com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public PayoutServiceImpl(PayoutOrderRepository payoutMapper, SettleService settleService, ObjectProvider<RiskApi> riskApiProvider) {
        this(payoutMapper, settleService, riskApiProvider, null, null, null, null);
    }

    public PayoutServiceImpl(PayoutOrderRepository payoutMapper, SettleService settleService, ObjectProvider<RiskApi> riskApiProvider, ObjectProvider<ReconApi> reconApiProvider, ObjectProvider<MerchantQueryApi> merchantApiProvider, ObjectProvider<AccountFreezeApi> freezeApiProvider) {
        this(payoutMapper, settleService, riskApiProvider, reconApiProvider, merchantApiProvider, freezeApiProvider, null);
    }

    @Autowired
    public PayoutServiceImpl(PayoutOrderRepository payoutMapper, SettleService settleService, ObjectProvider<RiskApi> riskApiProvider, ObjectProvider<ReconApi> reconApiProvider, ObjectProvider<MerchantQueryApi> merchantApiProvider, ObjectProvider<AccountFreezeApi> freezeApiProvider, TransactionTemplate transactionTemplate) {
        this.payoutMapper = payoutMapper;
        this.settleService = settleService;
        this.riskApiProvider = riskApiProvider;
        this.reconApiProvider = reconApiProvider;
        this.merchantApiProvider = merchantApiProvider;
        this.freezeApiProvider = freezeApiProvider;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public PayoutOrderPO create(String tenantId, String settleNo, long amount, String payeeAccountNo, String createdBy) {
        return create(tenantId, settleNo, amount, payeeAccountNo, createdBy, null, null);
    }

    @Override
    public PayoutOrderPO create(String tenantId, String settleNo, long amount, String payeeAccountNo, String createdBy, String mchNo, String accountNo) {
        return create(tenantId, settleNo, amount, payeeAccountNo, createdBy, mchNo, accountNo, null);
    }

    @Override
    public PayoutOrderPO create(String tenantId, String settleNo, long amount, String payeeAccountNo, String createdBy, String mchNo, String accountNo, String payeeName) {
        if (mchNo == null || mchNo.isBlank() || accountNo == null || accountNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "划付必须绑定商户与账户，无法确定安全作用域");
        }
        SettleOrderPO settle = settleService.require(tenantId, settleNo);
        if (!"CONFIRMED".equals(settle.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "结算单未确认");
        }
        if (amount <= 0L || amount > settle.net) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "划付金额超过应结金额");
        }
        Long valid = payoutMapper.selectCount(new Query<PayoutOrderPO>().eq("tenant_id", tenantId).eq("settle_no", settleNo).in("status", "DRAFT", "REVIEWED", "SUBMITTED", "PAID"));
        if (valid != null && valid > 0L) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "该结算单已存在有效划付单，不能重复创建");
        }
        // §10.7：疑似重复付款被标记后冻结该结算单后续划付，先人工核对再放开。
        Long frozen = payoutMapper.selectCount(new Query<PayoutOrderPO>()
                .eq("tenant_id", tenantId).eq("settle_no", settleNo)
                .eq("manual_required", 1));
        if (frozen != null && frozen > 0L) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "该结算单存在疑似重复付款，已冻结后续划付，请先人工核对");
        }
        PayoutOrderPO po = new PayoutOrderPO();
        po.payoutNo = "PO" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.settleNo = settleNo;
        po.tenantId = tenantId;
        po.amount = amount;
        po.payeeAccountNo = payeeAccountNo;
        po.payeeName = payeeName;
        po.mchNo = mchNo;
        po.accountNo = accountNo;
        po.createdBy = createdBy;
        po.status = "DRAFT";
        payoutMapper.insert(po);
        opLogJson(tenantId, createdBy, "PAYOUT_CREATE", po.payoutNo,
                "{\"settleNo\":\"" + settleNo + "\",\"amount\":" + amount
                        + ",\"status\":\"DRAFT\"}");
        return po;
    }

    @Override
    public PayoutOrderPO review(String tenantId, String payoutNo, String reviewer1, String reviewer2, String reviewer1Role, String reviewer2Role) {
        PayoutOrderPO po = require(tenantId, payoutNo);
        if (!"DRAFT".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        String createdBy = po.createdBy;
        if (createdBy == null || createdBy.isBlank()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "划付单缺少创建人，禁止复核");
        }
        if (reviewer1 == null || reviewer2 == null || reviewer1.isBlank() || reviewer2.isBlank() || reviewer1.equalsIgnoreCase(reviewer2) || reviewer1.equals(createdBy) || reviewer2.equals(createdBy)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "划付必须双人复核且不得同人");
        }
        if (reviewer1Role == null || reviewer1Role.isBlank() || reviewer2Role == null || reviewer2Role.isBlank() || reviewer1Role.equalsIgnoreCase(reviewer2Role)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "复核人必须属于不同角色组");
        }
        SettleOrderPO settle = settleService.require(tenantId, po.settleNo);
        long amount = po.amount == null ? 0L : po.amount;
        if (amount <= 0L || amount > settle.net) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "划付金额超过应结金额");
        }
        if (po.payeeAccountNo == null || po.payeeAccountNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "收款方账户不能为空");
        }
        MerchantQueryApi merchant = merchantApiProvider == null ? null : merchantApiProvider.getIfAvailable();
        if (merchant == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "收款账户校验服务不可用");
        }
        // F09 P2 掩码口径：payoutAccountValid 只认 account_no_mask（形如 "****1234"），
        // 传全号一律判无效。payeeAccountNo 全链路（create 入参 → PO → 本处）应只流转掩码；
        // 长度超过掩码形态的入参会被实现层判无效并 warn（fail-closed）。
        if (!merchant.payoutAccountValid(tenantId, po.payeeAccountNo)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "收款账户无效或未生效");
        }
        ReconApi recon = reconApiProvider == null ? null : reconApiProvider.getIfAvailable();
        if (recon == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "对账服务不可用，禁止划付");
        }
        ReconApi.SettlementReadiness readiness = recon.settlementReadiness(tenantId, settle.period, null);
        if (readiness == null || readiness.openDiffCount() > 0L) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "存在未处置对账差异，禁止划付");
        }
        if (!tenantId.equals(settle.tenantId) || !po.settleNo.equals(settle.settleNo)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "划付与结算单归属不一致");
        }
        long prior = payoutMapper.selectList(new Query<PayoutOrderPO>().eq("tenant_id", tenantId).eq("settle_no", po.settleNo).in("status", "REVIEWED", "SUBMITTED", "PAID")).stream().mapToLong(p -> p.amount == null ? 0L : p.amount).sum();
        if (prior + amount > settle.net) {
            throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "前置划付累计 " + prior + " + 本次 " + amount + " 超过应结 " + settle.net);
        }
        po.reviewer1 = reviewer1;
        po.reviewer2 = reviewer2;
        po.status = "REVIEWED";
        payoutMapper.update(po, new Update<PayoutOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        opLogJson(tenantId, reviewer1, "PAYOUT_REVIEW", payoutNo,
                "{\"amount\":" + amount + ",\"from\":\"DRAFT\",\"to\":\"REVIEWED\"}");
        return po;
    }

    @Override
    public PayoutOrderPO submit(String tenantId, String payoutNo) {
        PayoutOrderPO po = require(tenantId, payoutNo);
        if (!"REVIEWED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        if (po.mchNo == null || po.mchNo.isBlank() || po.accountNo == null || po.accountNo.isBlank()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "划付缺少商户/账户绑定，禁止提交");
        }
        RiskApi risk = riskApiProvider == null ? null : riskApiProvider.getIfAvailable();
        if (risk == null) {
            throw new BizException(CommonErrorCode.RISK_REJECTED, "风控服务不可用，禁止提交划付");
        }
        if (risk.underLegalHold(new RiskApi.HoldScope(tenantId, po.mchNo, po.accountNo, null))) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "司法保全中，禁止提交划付");
        }
        AccountFreezeApi freeze = freezeApiProvider == null ? null : freezeApiProvider.getIfAvailable();
        if (freeze == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "账务冻结服务不可用，禁止提交划付");
        }
        long amount = po.amount == null ? 0L : po.amount;
        runInTx(() -> {
            freeze.payoutFromFrozen(tenantId, po.mchNo, amount, po.payoutNo);
            po.status = "SUBMITTED";
            po.submittedAt = LocalDateTime.now();
            payoutMapper.update(po, new Update<PayoutOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        });
        opLogJson(tenantId, po.createdBy, "PAYOUT_SUBMIT", payoutNo,
                "{\"amount\":" + amount + ",\"from\":\"REVIEWED\",\"to\":\"SUBMITTED\"}");
        return po;
    }

    /**
     * V105（§10.3：失败重试 3 次转人工，不新增状态值）。
     *
     * <p>口径：failCount&lt;3 → 复用 REVIEWED（已复核，可直接再 submit 走 payoutFromFrozen 重试，
     * 不退回 DRAFT 重复复核）；failCount≥3 → REJECTED + manual_required=1 +
     * P1 告警 {@link #RULE_RETRY_EXHAUSTED}（同规则同对象幂等），不再自动重试。</p>
     */
    @Override
    public PayoutOrderPO markFailed(String tenantId, String payoutNo, String reason) {
        return markFailedInternal(tenantId, payoutNo, reason, false);
    }

    private PayoutOrderPO markFailedInternal(String tenantId, String payoutNo, String reason, boolean forceManual) {
        PayoutOrderPO po = require(tenantId, payoutNo);
        if (!"SUBMITTED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        AccountFreezeApi freeze = freezeApiProvider == null ? null : freezeApiProvider.getIfAvailable();
        if (freeze == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "账务冻结服务不可用，禁止回执失败");
        }
        long amount = po.amount == null ? 0L : po.amount;
        int failCount = (po.failCount == null ? 0 : po.failCount) + 1;
        boolean manual = forceManual || failCount >= MAX_RETRY;
        runInTx(() -> {
            freeze.refreezeInTransit(tenantId, po.mchNo, amount, po.payoutNo);
            po.failCount = failCount;
            po.failReason = reason;
            // <3：回 REVIEWED 允许重新提交重试；≥3（或退票强制）：REJECTED 终态 + 转人工。
            po.status = manual ? "REJECTED" : "REVIEWED";
            if (manual) {
                po.manualRequired = 1;
            }
            payoutMapper.update(po, new Update<PayoutOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        });
        if (manual && !forceManual) {
            raiseAlert(RULE_RETRY_EXHAUSTED, po.payoutNo);
        }
        opLogJson(tenantId, null, manual ? "PAYOUT_MANUAL_REQUIRED" : "PAYOUT_FAILED",
                po.payoutNo, "{\"amount\":" + amount + ",\"failCount\":" + failCount
                        + ",\"status\":\"" + po.status + "\"}");
        return po;
    }

    /** 退票转人工告警：治理域不可用时记日志不伪造成功；manual_required=1 已是持久化处置标记。 */
    private void raiseReturnedManualAlert(PayoutOrderPO po) {
        raiseAlert(RULE_RETURNED_MANUAL, po.payoutNo);
    }

    private void raiseAlert(String ruleCode, String payoutNo) {
        AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
        if (alertApi == null) {
            log.warn("alert api unavailable, payout alert skipped, rule={}, payoutNo={}", ruleCode, payoutNo);
            return;
        }
        if (alertApi.existsOpen(ruleCode, payoutNo)) {
            return;
        }
        AlertApi.Alert alert = alertApi.raise(AlertApi.LEVEL_P1, ruleCode, payoutNo);
        log.warn("payout alert raised, rule={}, alertNo={}, payoutNo={}", ruleCode, alert.alertNo(), payoutNo);
    }

    @Override
    public PayoutOrderPO markPaid(String tenantId, String payoutNo) {
        PayoutOrderPO po = require(tenantId, payoutNo);
        if (!"SUBMITTED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        // P1-15：置已划付必须以回单核对通过为前置；无回单或 matched=0 一律拒绝。
        requireReceiptMatched(tenantId, payoutNo);
        // §10.7：同一指令重复出账检测——同结算单 + 同收款账户 + 同金额已 PAID，视为疑似重复付款。
        detectDuplicatePayment(po);
        AccountFreezeApi freeze = freezeApiProvider == null ? null : freezeApiProvider.getIfAvailable();
        if (freeze == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "账务冻结服务不可用，禁止回执到账");
        }
        long amount = po.amount == null ? 0L : po.amount;
        runInTx(() -> {
            freeze.settleInTransit(tenantId, po.mchNo, amount, po.payoutNo);
            po.status = "PAID";
            po.paidAt = LocalDateTime.now();
            // §10.7：指令/复核/回执/退票归档 5 年；到期由 T-PAYOUT-ARCHIVE 任务归档。
            po.archiveStatus = "PENDING";
            po.archiveDueAt = po.paidAt.plusYears(5);
            payoutMapper.update(po, new Update<PayoutOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        });
        opLog(tenantId, "settle", "PAYOUT_MARK_PAID", payoutNo);
        return po;
    }

    /** S09 接线：操作日志（未装配/写失败降级，不阻断）。 */
    private void opLog(String tenantId, String module, String action, String targetRef) {
        opLogJson(tenantId, null, action, targetRef, null);
    }

    /** §15.6.1 资金操作日志：操作人/动作/单号/金额/状态变化（afterJson 已脱敏）。 */
    private void opLogJson(String tenantId, String operator, String action, String targetRef,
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
                    tenantId, operator == null || operator.isBlank() ? "SYSTEM" : operator,
                    "PAYOUT", action, targetRef, null, afterJson,
                    com.pay.milipay.common.trace.TraceContext.traceId()));
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(PayoutServiceImpl.class)
                    .warn("action=OP_LOG_WRITE_FAILED module=PAYOUT op={} reason={}",
                            action, e.getMessage());
        }
    }

    private void runInTx(Runnable action) {
        if (transactionTemplate != null) {
            transactionTemplate.executeWithoutResult(status -> action.run());
        } else {
            action.run();
        }
    }

    /** S07：登记回单（待核对），同一划付单幂等。 */
    @Override
    public com.pay.milipay.settle.repository.model.PayoutReceiptPO recordReceipt(
            String tenantId, String payoutNo, String remark) {
        require(tenantId, payoutNo);
        requireReceiptRepository();
        var existing = payoutReceiptRepository.selectByPayoutNo(tenantId, payoutNo);
        if (existing != null) {
            existing.remark = remark;
            existing.receivedAt = LocalDateTime.now();
            payoutReceiptRepository.update(existing, new Update<com.pay.milipay.settle.repository.model.PayoutReceiptPO>()
                    .eq("id", existing.id).eq("tenant_id", existing.tenantId));
            return existing;
        }
        var po = new com.pay.milipay.settle.repository.model.PayoutReceiptPO();
        po.tenantId = tenantId;
        po.payoutNo = payoutNo;
        po.matched = 0;
        po.receivedAt = LocalDateTime.now();
        po.remark = remark;
        po.createdBy = "SYSTEM";
        payoutReceiptRepository.insert(po);
        return po;
    }

    /** S07：回单核对结果，只写 matched，不新增划付状态值（兼容旧接口，无七要素）。 */
    @Override
    public com.pay.milipay.settle.repository.model.PayoutReceiptPO matchReceipt(
            String tenantId, String payoutNo, boolean matched, String remark) {
        require(tenantId, payoutNo);
        requireReceiptRepository();
        var po = payoutReceiptRepository.selectByPayoutNo(tenantId, payoutNo);
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND,
                    "回单未登记，不能核对");
        }
        po.matched = matched ? 1 : 0;
        po.remark = remark;
        payoutReceiptRepository.update(po, new Update<com.pay.milipay.settle.repository.model.PayoutReceiptPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
        return po;
    }

    /**
     * §10.7：回单七要素逐项比对（指令号/金额/收款户名/账号/状态/机构流水号/时间）。
     *
     * <p>全部一致才写 matched=1；任一项不一致写 mismatch_fields、保持 matched=0，
     * 并落 {@link #RULE_RECEIPT_MISMATCH} 告警（不得仅凭机构返回"成功"结案）。</p>
     */
    @Override
    public com.pay.milipay.settle.repository.model.PayoutReceiptPO matchReceipt(
            String tenantId, String payoutNo, ReceiptCheck check, String remark) {
        PayoutOrderPO payout = require(tenantId, payoutNo);
        requireReceiptRepository();
        if (check == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "回单七要素不能为空");
        }
        var po = payoutReceiptRepository.selectByPayoutNo(tenantId, payoutNo);
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "回单未登记，不能核对");
        }
        po.receiptNo = check.receiptNo();
        po.instructionNo = check.instructionNo();
        po.receiptAmount = check.receiptAmount();
        po.payeeName = check.payeeName();
        po.payeeAccountNoMask = check.payeeAccountNoMask();
        po.receiptStatus = check.receiptStatus();
        po.institutionSerialNo = check.institutionSerialNo();
        po.receiptTime = check.receiptTime();
        po.remark = remark;
        java.util.List<String> mismatch = new java.util.ArrayList<>();
        if (!payoutNo.equals(check.instructionNo())) {
            mismatch.add("instruction_no");
        }
        if (payout.amount != null && check.receiptAmount() != null
                && !payout.amount.equals(check.receiptAmount())) {
            mismatch.add("amount");
        }
        if (payout.payeeName != null && check.payeeName() != null
                && !payout.payeeName.equals(check.payeeName())) {
            mismatch.add("payee_name");
        }
        if (payout.payeeAccountNo != null && check.payeeAccountNoMask() != null
                && !sameAccount(payout.payeeAccountNo, check.payeeAccountNoMask())) {
            mismatch.add("payee_account_no");
        }
        if (check.receiptStatus() == null
                || !"SUCCESS".equalsIgnoreCase(check.receiptStatus())) {
            mismatch.add("status");
        }
        if (check.institutionSerialNo() == null || check.institutionSerialNo().isBlank()) {
            mismatch.add("institution_serial_no");
        }
        if (check.receiptTime() == null) {
            mismatch.add("receipt_time");
        }
        if (payout.amount == null || check.receiptAmount() == null) {
            mismatch.add("amount_missing");
        }
        po.mismatchFields = mismatch.isEmpty() ? null : String.join(",", mismatch);
        po.matched = mismatch.isEmpty() ? 1 : 0;
        payoutReceiptRepository.update(po,
                new Update<com.pay.milipay.settle.repository.model.PayoutReceiptPO>()
                        .eq("id", po.id).eq("tenant_id", po.tenantId));
        if (!mismatch.isEmpty()) {
            raiseAlert(RULE_RECEIPT_MISMATCH, payoutNo);
        }
        return po;
    }

    /** 账号比对：允许双方均为掩码形态；掩码不同即视为不一致。 */
    private static boolean sameAccount(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        return expected.equals(actual)
                || expected.endsWith(actual.replace("*", ""))
                || actual.endsWith(expected.replace("*", ""));
    }

    /** §10.7：同一指令重复出账（同结算单 + 同收款账户 + 同金额已 PAID）立即转人工并告警。 */
    private void detectDuplicatePayment(PayoutOrderPO po) {
        long amount = po.amount == null ? 0L : po.amount;
        List<PayoutOrderPO> paid = payoutMapper.selectList(new Query<PayoutOrderPO>()
                .eq("tenant_id", po.tenantId)
                .eq("settle_no", po.settleNo)
                .eq("status", "PAID")
                .ne("payout_no", po.payoutNo));
        boolean duplicated = paid.stream().anyMatch(p -> p.amount != null && p.amount == amount
                && java.util.Objects.equals(p.payeeAccountNo, po.payeeAccountNo));
        if (!duplicated) {
            return;
        }
        po.manualRequired = 1;
        payoutMapper.update(po, new Update<PayoutOrderPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
        raiseAlert(RULE_DUPLICATE_PAYMENT, po.payoutNo);
        throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                "疑似重复付款：同指令已出账，已冻结后续划付并告警");
    }

    /**
     * S07/P1-16：退票处置闭环（裁决 2，不新增状态值）。
     *
     * <p>复用失败流程：SUBMITTED → REJECTED（in_transit→frozen 由 markFailed 完成），
     * {@code failure_type=RETURNED} 现状保留；新增处置动作：{@code manual_required=1}
     * 持久化"待人工处置"标志 + 经 {@link AlertApi} 落转人工告警（P1，存在同规则同对象
     * 未恢复告警时不重复上报）。</p>
     *
     * <p>冻结资金去向：显式转人工待财务处理——冻结保留在 frozen 区。理由：
     * {@code refreezeInTransit} 的设计意图即"保证下一次 payoutFromFrozen 可用"，
     * 退票后重新划付（新建划付单 submit 走 payoutFromFrozen）直接可用；若自动释放
     * frozen→available 反而切断重付路径，且自动释放会使"重付或线下退款"的人工决策
     * 失去资金抓手。资金去向因此收敛为"冻结保留、待人工处置"，由告警驱动。</p>
     */
    @Override
    public PayoutOrderPO markReturned(String tenantId, String payoutNo, String reason) {
        // 退票强制转人工（不占重试次数）：SUBMITTED → REJECTED + manual_required=1（见 markFailedInternal）。
        PayoutOrderPO po = markFailedInternal(tenantId, payoutNo, reason, true);
        po.failureType = "RETURNED";
        payoutMapper.update(po, new Update<PayoutOrderPO>()
                .eq("id", po.id).eq("tenant_id", po.tenantId));
        this.raiseReturnedManualAlert(po);
        opLog(tenantId, "settle", "PAYOUT_RETURNED", payoutNo);
        return po;
    }

    /** P1-15：按 payout_no 查回单，要求存在且 matched=1，否则拒绝置已划付。 */
    private void requireReceiptMatched(String tenantId, String payoutNo) {
        requireReceiptRepository();
        com.pay.milipay.settle.repository.model.PayoutReceiptPO receipt =
                payoutReceiptRepository.selectByPayoutNo(tenantId, payoutNo);
        if (receipt == null || receipt.matched == null || receipt.matched != 1) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "回单未核对通过，不能置已划付");
        }
        // §10.7：七要素不一致的回单即使 matched 被误置 1 也不得置已划付。
        if (receipt.mismatchFields != null && !receipt.mismatchFields.isBlank()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "回单七要素不一致（" + receipt.mismatchFields + "），不能置已划付");
        }
    }

    private void requireReceiptRepository() {
        if (payoutReceiptRepository == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "回单仓储未装配");
        }
    }

    public PayoutOrderPO require(String tenantId, String payoutNo) {
        PayoutOrderPO po = payoutMapper.selectOne(new Query<PayoutOrderPO>()
                .eq("tenant_id", tenantId).eq("payout_no", payoutNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }
}
