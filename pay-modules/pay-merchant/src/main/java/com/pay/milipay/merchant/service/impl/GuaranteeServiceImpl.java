package com.pay.milipay.merchant.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.repository.GuaranteeFlowRepository;
import com.pay.milipay.merchant.repository.MerchantOutboxMessageRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.SpDepositRepository;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.model.GuaranteeFlowPO;
import com.pay.milipay.merchant.repository.model.MerchantOutboxMessagePO;
import com.pay.milipay.merchant.repository.model.SpDepositPO;
import com.pay.milipay.merchant.repository.model.SpProfilePO;
import com.pay.milipay.merchant.service.GuaranteeService;
import java.time.LocalDateTime;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * FIN-09：保证金台账。租户库 sp_deposit 先写，平台库 guarantee_flow 后写；
 * 平台写失败落补偿 outbox（guarantee.flow.compensate），由补偿任务重放。
 */
@Service
@ConditionalOnProperty(prefix = "pay.db", name = "enabled", havingValue = "true")
public class GuaranteeServiceImpl implements GuaranteeService {

    private static final Logger log = LoggerFactory.getLogger(GuaranteeServiceImpl.class);

    private final SpDepositRepository depositMapper;
    private final SpProfileRepository spMapper;
    private final GuaranteeFlowRepository flowMapper;
    private final MerchantOutboxMessageRepository outboxMapper;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate tenantTx;
    private final TransactionTemplate platformTx;

    /** P1-17：审批单交叉校验；未装配时拒绝（fail-closed），防止审批单号伪造绕过审批。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.ApprovalApi> approvalApiProvider;

    /** S09：操作日志契约（LogWriteApi 基础批）；未装配（单测）时跳过，写失败由实现方降级。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public GuaranteeServiceImpl(SpDepositRepository depositMapper, SpProfileRepository spMapper,
                                GuaranteeFlowRepository flowMapper,
                                MerchantOutboxMessageRepository outboxMapper,
                                ObjectMapper objectMapper,
                                @Qualifier("tenantTransactionManager") PlatformTransactionManager tenantManager,
                                @Qualifier("platformTransactionManager") PlatformTransactionManager platformManager) {
        this.depositMapper = depositMapper;
        this.spMapper = spMapper;
        this.flowMapper = flowMapper;
        this.outboxMapper = outboxMapper;
        this.objectMapper = objectMapper;
        this.tenantTx = new TransactionTemplate(tenantManager);
        this.platformTx = new TransactionTemplate(platformManager);
    }

    @Override
    public GuaranteeView view(String tenantId, String spNo) {
        SpDepositPO deposit = findDeposit(tenantId, spNo);
        SpProfilePO sp = findSp(tenantId, spNo);
        long amount = nz(deposit == null ? null : deposit.amount);
        long frozen = nz(deposit == null ? null : deposit.frozenAmount);
        long deducted = nz(deposit == null ? null : deposit.deductedAmount);
        long refunded = nz(deposit == null ? null : deposit.refundedAmount);
        long available = nz(deposit == null ? null : deposit.balance);
        long required = nz(sp == null ? null : sp.guaranteeAmount);
        return new GuaranteeView(amount, frozen, deducted, refunded, available, required,
                Math.max(0L, required - available));
    }

    @Override
    public GuaranteeFlowPO pay(String tenantId, String spNo, long amountFen, String refNo, String operator) {
        return apply(tenantId, spNo, "PAY", amountFen, refNo, null, operator, deposit -> {
            deposit.amount = nz(deposit.amount) + amountFen;
            deposit.balance = nz(deposit.balance) + amountFen;
        });
    }

    @Override
    public GuaranteeFlowPO freeze(String tenantId, String spNo, long amountFen, String refNo, String operator) {
        return apply(tenantId, spNo, "FREEZE", amountFen, refNo, null, operator, deposit -> {
            if (nz(deposit.balance) < amountFen) {
                throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "保证金可用余额不足");
            }
            deposit.frozenAmount = nz(deposit.frozenAmount) + amountFen;
            deposit.balance = nz(deposit.balance) - amountFen;
        });
    }

    @Override
    public GuaranteeFlowPO deduct(String tenantId, String spNo, long amountFen, String refNo,
                                  String approvalNo, String operator) {
        requireApproval(tenantId, spNo, "DEDUCT", amountFen, refNo, approvalNo, operator);
        GuaranteeFlowPO flow = apply(tenantId, spNo, "DEDUCT", amountFen, refNo, approvalNo,
                operator, deposit -> {
            if (nz(deposit.frozenAmount) < amountFen) {
                throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "保证金冻结余额不足");
            }
            deposit.frozenAmount = nz(deposit.frozenAmount) - amountFen;
            deposit.deductedAmount = nz(deposit.deductedAmount) + amountFen;
        });
        markApprovalExecuted(approvalNo);
        opLog(tenantId, operator, "DEDUCT", flow.flowNo,
                "保证金抵扣：业务单 " + refNo + "，金额（分）" + amountFen + "，审批单 " + approvalNo);
        return flow;
    }

    @Override
    public GuaranteeFlowPO refund(String tenantId, String spNo, long amountFen, String refNo,
                                  String approvalNo, String operator) {
        requireApproval(tenantId, spNo, "REFUND", amountFen, refNo, approvalNo, operator);
        GuaranteeFlowPO flow = apply(tenantId, spNo, "REFUND", amountFen, refNo, approvalNo,
                operator, deposit -> {
            if (nz(deposit.balance) < amountFen) {
                throw new BizException(CommonErrorCode.AMOUNT_EXCEEDED, "保证金可用余额不足");
            }
            deposit.balance = nz(deposit.balance) - amountFen;
            deposit.amount = nz(deposit.amount) - amountFen;
            deposit.refundedAmount = nz(deposit.refundedAmount) + amountFen;
        });
        markApprovalExecuted(approvalNo);
        opLog(tenantId, operator, "REFUND", flow.flowNo,
                "保证金退还：业务单 " + refNo + "，金额（分）" + amountFen + "，审批单 " + approvalNo);
        return flow;
    }

    private GuaranteeFlowPO apply(String tenantId, String spNo, String bizType, long amountFen,
                                  String refNo, String approvalNo, String operator,
                                  java.util.function.Consumer<SpDepositPO> mutation) {
        if (tenantId == null || spNo == null || amountFen <= 0) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SpDepositPO[] holder = new SpDepositPO[1];
        tenantTx.executeWithoutResult(status -> {
            SpDepositPO deposit = findDeposit(tenantId, spNo);
            if (deposit == null) {
                deposit = new SpDepositPO();
                deposit.depositNo = "GD" + System.currentTimeMillis()
                        + UUID.randomUUID().toString().substring(0, 4);
                deposit.tenantId = tenantId;
                deposit.spNo = spNo;
                deposit.amount = 0L;
                deposit.frozenAmount = 0L;
                deposit.deductedAmount = 0L;
                deposit.refundedAmount = 0L;
                deposit.balance = 0L;
                deposit.status = "ACTIVE";
                mutation.accept(deposit);
                depositMapper.insert(deposit);
            } else {
                mutation.accept(deposit);
                depositMapper.update(deposit, new com.pay.milipay.merchant.repository.Update<SpDepositPO>()
                        .eq("id", deposit.id).eq("tenant_id", tenantId));
            }
            holder[0] = deposit;
        });
        SpDepositPO deposit = holder[0];
        GuaranteeFlowPO flow = new GuaranteeFlowPO();
        flow.flowNo = "GF" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        flow.tenantId = tenantId;
        flow.spNo = spNo;
        flow.bizType = bizType;
        flow.amount = amountFen;
        flow.balanceAfter = nz(deposit.balance);
        flow.refNo = refNo;
        flow.approvalNo = approvalNo;
        flow.operator = operator == null || operator.isBlank() ? "SYSTEM" : operator;
        flow.occurredAt = LocalDateTime.now();
        try {
            platformTx.executeWithoutResult(status -> flowMapper.insert(flow));
        } catch (RuntimeException e) {
            log.error("guarantee_flow write failed, compensate tenant={} sp={} flow={}",
                    tenantId, spNo, flow.flowNo, e);
            compensate(deposit, flow, e);
        }
        return flow;
    }

    private void compensate(SpDepositPO deposit, GuaranteeFlowPO flow, RuntimeException cause) {
        try {
            MerchantOutboxMessagePO outbox = new MerchantOutboxMessagePO();
            outbox.messageNo = "MSG" + System.currentTimeMillis()
                    + UUID.randomUUID().toString().substring(0, 4);
            outbox.tenantId = flow.tenantId;
            outbox.aggregateType = "GUARANTEE";
            outbox.aggregateId = flow.flowNo;
            outbox.eventType = "guarantee.flow.compensate";
            outbox.payloadJson = objectMapper.writeValueAsString(flow);
            outbox.status = "PENDING";
            outbox.retryCount = 0;
            outbox.nextRetryAt = LocalDateTime.now();
            outbox.lastError = "FLOW_WRITE_FAILED:" + cause.getClass().getSimpleName();
            tenantTx.executeWithoutResult(status -> outboxMapper.insert(outbox));
        } catch (Exception e) {
            log.error("guarantee compensation marker failed flow={}", flow.flowNo, e);
        }
    }

    private SpDepositPO findDeposit(String tenantId, String spNo) {
        return depositMapper.selectOne(new Query<SpDepositPO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).last("LIMIT 1"));
    }

    private SpProfilePO findSp(String tenantId, String spNo) {
        return spMapper.selectOne(new Query<SpProfilePO>()
                .eq("tenant_id", tenantId).eq("sp_no", spNo).last("LIMIT 1"));
    }

    /**
     * P1-17：审批单交叉校验——存在 + status=APPROVED + ref_no 与本次业务单（refNo）一致。
     * 校验服务未装配同样拒绝（fail-closed），统一文案"审批单无效或未通过"。
     *
     * <p>S09 升级（审批单闭环）：未携带审批单号时现场创建审批单（DRAFT，绑定业务单号）
     * 并拒绝执行——两段式发起；审批通过后携带审批单号重试，本方法再做
     * assertApproved 验真，执行成功后由 {@link #markApprovalExecuted} 置 EXECUTED 防重放。</p>
     */
    private void requireApproval(String tenantId, String spNo, String action, long amountFen,
                                 String refNo, String approvalNo, String operator) {
        com.pay.milipay.contracts.govern.ApprovalApi api = approvalApiProvider == null
                ? null : approvalApiProvider.getIfAvailable();
        if (api == null) {
            if (refNo == null || refNo.isBlank() || approvalNo == null || approvalNo.isBlank()) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "保证金抵扣/退还必须提供审批单号");
            }
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "审批单无效或未通过");
        }
        if (refNo == null || refNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "保证金抵扣/退还必须提供业务参考号");
        }
        if (approvalNo == null || approvalNo.isBlank()) {
            // 两段式幂等去重（39 号清单遗留 5）：已有未决审批单直接复用单号提示，不重复建 DRAFT
            String pending = api.findPendingByRef("GUARANTEE", refNo);
            if (pending != null && !pending.isBlank()) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "该业务单已有未决审批单 " + pending + "（绑定业务单 " + refNo + "），"
                                + "审批通过后携带审批单号重试，勿重复发起");
            }
            String created = api.createApproval(new com.pay.milipay.contracts.govern.ApprovalApi.CreateCommand(
                    "GUARANTEE", refNo, tenantId, amountFen,
                    operator == null || operator.isBlank() ? "SYSTEM" : operator,
                    java.util.List.of("ADMIN"),
                    "保证金" + ("DEDUCT".equals(action) ? "抵扣" : "退还") + "（业务单 " + refNo + "）",
                    "保证金 " + action + "：主体 " + spNo + "，业务单 " + refNo
                            + "，金额（分）" + amountFen));
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "审批单已创建 " + created + "（绑定业务单 " + refNo + "），审批通过后携带审批单号重试");
        }
        api.assertApproved(null, refNo, approvalNo);
    }

    /** S09：执行成功后把审批单置 EXECUTED（防重放）；回写失败只留痕，不撤销已发生的资金动作。 */
    private void markApprovalExecuted(String approvalNo) {
        if (approvalNo == null || approvalNo.isBlank()) {
            return;
        }
        com.pay.milipay.contracts.govern.ApprovalApi api = approvalApiProvider == null
                ? null : approvalApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        try {
            api.markExecuted(approvalNo);
        } catch (RuntimeException e) {
            log.error("审批单执行状态回写失败 approvalNo={}", approvalNo, e);
        }
    }

    /** S09：操作日志（LogWriteApi 契约）——操作人/动作/对象/摘要；未装配跳过，失败由实现方降级。 */
    private void opLog(String tenantId, String operator, String action, String targetRef,
                       String summary) {
        com.pay.milipay.contracts.govern.LogWriteApi writer = logWriteApiProvider == null
                ? null : logWriteApiProvider.getIfAvailable();
        if (writer == null) {
            return;
        }
        writer.appendOpLog(new com.pay.milipay.contracts.govern.LogWriteApi.OpLogEntry(
                tenantId, operator == null || operator.isBlank() ? "SYSTEM" : operator,
                "GUARANTEE", action, targetRef, null, summary,
                com.pay.milipay.common.trace.TraceContext.traceId()));
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
