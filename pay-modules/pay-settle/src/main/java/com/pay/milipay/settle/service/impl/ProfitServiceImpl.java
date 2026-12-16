package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.DualConfirmationApi;
import com.pay.milipay.kernel.money.FeeCalculator;
import com.pay.milipay.kernel.money.Rounding;
import com.pay.milipay.settle.domain.ProfitChainValidator;
import com.pay.milipay.settle.repository.ProfitBillRepository;
import com.pay.milipay.settle.repository.ProfitOrderRepository;
import com.pay.milipay.settle.repository.Query;
import com.pay.milipay.settle.repository.Update;
import com.pay.milipay.settle.repository.model.ProfitBillPO;
import com.pay.milipay.settle.repository.model.ProfitOrderPO;
import com.pay.milipay.settle.service.ProfitService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 分润服务实现：单级/链式分润计算（FeeCalculator 费率引擎 + 链路校验）、确认与发放账单。
 *
 * <p>发放通道仅限 BANK / OFFSET，禁止"转余额"（F10）；存量 BALANCE 账单
 * 走双人确认后的改派/作废闭环。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class ProfitServiceImpl implements ProfitService {

    private final ProfitOrderRepository orderMapper;
    private final ProfitBillRepository billMapper;
    private final TransactionTemplate transactionTemplate;
    private final ObjectProvider<DualConfirmationApi> dualConfirmationProvider;

    /** S09：审批单附加闸门（ApprovalApi 契约）；未装配（单测/旧部署）时行为与现有一致。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.ApprovalApi> approvalApiProvider;

    /** S09：操作日志契约（LogWriteApi 基础批）；未装配（单测）时跳过，写失败由实现方降级。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public ProfitServiceImpl(ProfitOrderRepository orderMapper, ProfitBillRepository billMapper,
                             TransactionTemplate transactionTemplate) {
        this(orderMapper, billMapper, transactionTemplate, null);
    }

    @Autowired
    public ProfitServiceImpl(ProfitOrderRepository orderMapper, ProfitBillRepository billMapper,
                             TransactionTemplate transactionTemplate,
                             ObjectProvider<DualConfirmationApi> dualConfirmationProvider) {
        this.orderMapper = orderMapper;
        this.billMapper = billMapper;
        this.transactionTemplate = transactionTemplate;
        this.dualConfirmationProvider = dualConfirmationProvider;
    }

    @Override
    public ProfitOrderPO calculate(String tenantId, String period, String spNo, int level,
                                   long baseAmount, int rateBp, String ruleVersion) {
        if (level < 1 || level > 3 || baseAmount == 0 || rateBp < 0 || rateBp > 10000) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ProfitOrderPO po = new ProfitOrderPO();
        po.profitNo = "PF" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.period = period;
        po.spNo = spNo;
        po.agentLevel = level;
        po.baseAmount = baseAmount;
        po.rateBp = rateBp;
        po.amount = amountOf(baseAmount, rateBp);
        po.ruleVersion = ruleVersion;
        po.sumCheck = 1;
        po.status = "CALCULATED";
        orderMapper.insert(po);
        return po;
    }

    @Override
    public List<ProfitOrderPO> calculateChain(String tenantId, String period, String spNo,
                                              List<ProfitService.ChainShare> shares,
                                              long serviceProviderEntitlementFen, String ruleVersion) {
        if (shares == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        List<ProfitOrderPO> orders = new ArrayList<>();
        List<ProfitChainValidator.LevelShare> validation = new ArrayList<>();
        for (ProfitService.ChainShare share : shares) {
            long amount = amountOf(share.baseAmountFen(), share.rateBp());
            validation.add(new ProfitChainValidator.LevelShare(share.level(), share.rateBp(), amount));
            ProfitOrderPO po = new ProfitOrderPO();
            po.tenantId = tenantId;
            po.period = period;
            po.spNo = spNo;
            po.agentLevel = share.level();
            po.baseAmount = share.baseAmountFen();
            po.rateBp = share.rateBp();
            po.amount = amount;
            po.ruleVersion = ruleVersion;
            po.sumCheck = 1;
            po.status = "CALCULATED";
            orders.add(po);
        }
        ProfitChainValidator.validate(validation, serviceProviderEntitlementFen);
        transactionTemplate.executeWithoutResult(status -> orders.forEach(po -> {
            po.profitNo = "PF" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
            orderMapper.insert(po);
        }));
        return orders;
    }

    private static long amountOf(long baseAmountFen, int rateBp) {
        boolean negative = baseAmountFen < 0;
        long base = Math.abs(baseAmountFen);
        long fee = FeeCalculator.calculate(
                new FeeCalculator.FeeRequest(base, rateBp, null, null, Rounding.HALF_UP)).feeFen();
        return negative ? -fee : fee;
    }

    @Override
    public ProfitOrderPO confirm(String tenantId, String profitNo, String confirmedBy) {
        ProfitOrderPO po = require(tenantId, profitNo);
        if (!"CALCULATED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        po.status = "CONFIRMED";
        po.confirmedBy = confirmedBy;
        po.confirmedAt = LocalDateTime.now();
        orderMapper.update(po, new Update<ProfitOrderPO>().eq("id", po.id).eq("tenant_id", po.tenantId));
        opLog(tenantId, confirmedBy, "PROFIT_CONFIRM", profitNo,
                "{\"profitNo\":\"" + profitNo + "\",\"amount\":" + po.amount
                        + ",\"status\":\"CONFIRMED\"}");
        return po;
    }

    @Override
    public ProfitBillPO createBill(String tenantId, String profitNo, String payChannel) {
        ProfitOrderPO po = require(tenantId, profitNo);
        if (!"CONFIRMED".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "分润未确认");
        }
        ProfitBillPO bill = new ProfitBillPO();
        bill.billNo = "PB" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        bill.profitNo = profitNo;
        bill.tenantId = tenantId;
        bill.amount = po.amount;
        // F10 / 裁决 15：分润只能打款或抵扣；"转余额"是文档明令禁止的出口
        String channel = payChannel == null || payChannel.isBlank()
                ? "BANK" : payChannel.trim().toUpperCase();
        if ("BALANCE".equals(channel)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "分润不得转余额，只能 BANK / OFFSET");
        }
        if (!Set.of("BANK", "OFFSET").contains(channel)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "分润发放通道只能 BANK / OFFSET: " + channel);
        }
        bill.payChannel = channel;
        bill.status = "PENDING";
        billMapper.insert(bill);
        opLog(tenantId, null, "PROFIT_BILL_CREATE", bill.billNo,
                "{\"billNo\":\"" + bill.billNo + "\",\"profitNo\":\"" + profitNo
                        + "\",\"amount\":" + bill.amount + ",\"payChannel\":\"" + channel + "\"}");
        return bill;
    }

    @Override
    public ProfitBillPO markPaid(String tenantId, String billNo, String voucherNo) {
        ProfitBillPO bill = billMapper.selectOne(new Query<ProfitBillPO>()
                .eq("tenant_id", tenantId).eq("bill_no", billNo).last("LIMIT 1"));
        if (bill == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        bill.status = "PAID";
        bill.paidAt = LocalDateTime.now();
        bill.voucherNo = voucherNo;
        billMapper.update(bill, new Update<ProfitBillPO>().eq("id", bill.id).eq("tenant_id", bill.tenantId));
        opLog(tenantId, null, "PROFIT_ISSUE", billNo,
                "{\"billNo\":\"" + billNo + "\",\"voucherNo\":\"" + voucherNo
                        + "\",\"amount\":" + bill.amount + ",\"status\":\"PAID\"}");
        return bill;
    }

    @Override
    public List<ProfitOrderPO> list(String tenantId) {
        requireTenant(tenantId);
        return orderMapper.selectList(new Query<ProfitOrderPO>().eq("tenant_id", tenantId).orderByDesc("id"));
    }

    @Override
    public List<ProfitOrderPO> listAll() {
        return orderMapper.selectList(new Query<ProfitOrderPO>().orderByDesc("id"));
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "缺少租户，拒绝跨租户查询");
        }
    }

    @Override
    public ProfitService.ProfitSummary summaryBySp(String tenantId, String spNo) {
        requireTenant(tenantId);
        if (spNo == null || spNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "缺少服务商");
        }
        List<ProfitOrderPO> rows = orderMapper.selectList(
                new Query<ProfitOrderPO>().eq("tenant_id", tenantId).eq("sp_no", spNo));
        long amount = 0;
        long count = 0;
        for (ProfitOrderPO po : rows) {
            if ("PAID".equals(po.status)) {
                continue;
            }
            amount += po.amount == null ? 0 : po.amount;
            count++;
        }
        return new ProfitService.ProfitSummary(amount, count);
    }

    @Override
    public ProfitOrderPO detail(String tenantId, String profitNo) {
        return require(tenantId, profitNo);
    }

    private ProfitOrderPO require(String tenantId, String profitNo) {
        ProfitOrderPO po = orderMapper.selectOne(new Query<ProfitOrderPO>()
                .eq("tenant_id", tenantId).eq("profit_no", profitNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    /** F10：存量"转余额"账单清单（冻结待处理）。 */
    @Override
    public List<ProfitBillPO> listLegacyBalance() {
        return billMapper.selectList(new Query<ProfitBillPO>().eq("pay_channel", "BALANCE"));
    }

    /** F10：存量 BALANCE 改派为 BANK/OFFSET（双人确认后）。 */
    @Override
    public ProfitBillPO reassignLegacyBalance(String tenantId, String billNo, String payChannel,
                                              Long confirmationId, String operator) {
        return reassignLegacyBalance(tenantId, billNo, payChannel, confirmationId, operator, null);
    }

    /** S09：审批单为附加闸门（两段式）；带审批单号且已批时才执行。 */
    @Override
    public ProfitBillPO reassignLegacyBalance(String tenantId, String billNo, String payChannel,
                                              Long confirmationId, String operator,
                                              String approvalNo) {
        requireApprovalOrOpen("PROFIT_BALANCE_REASSIGN", tenantId, billNo, operator, approvalNo);
        assertLegacyConfirmed(billNo, confirmationId, operator);
        String channel = payChannel == null ? "" : payChannel.trim().toUpperCase();
        if (!Set.of("BANK", "OFFSET").contains(channel)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "改派只能 BANK / OFFSET: " + payChannel);
        }
        ProfitBillPO bill = legacyBill(tenantId, billNo);
        bill.payChannel = channel;
        billMapper.update(bill, new Update<ProfitBillPO>().eq("id", bill.id).eq("tenant_id", tenantId));
        markApprovalExecuted(approvalNo);
        opLog(tenantId, operator, "BALANCE_REASSIGN", billNo,
                "存量分润改派：BALANCE → " + channel + "，审批单 " + approvalNo);
        return bill;
    }

    /** F10：无法确认的存量 BALANCE 作废（FAILED + 原因码）。 */
    @Override
    public ProfitBillPO voidLegacyBalance(String tenantId, String billNo, Long confirmationId,
                                          String operator) {
        return voidLegacyBalance(tenantId, billNo, confirmationId, operator, null);
    }

    /** S09：审批单为附加闸门（两段式）；带审批单号且已批时才执行。 */
    @Override
    public ProfitBillPO voidLegacyBalance(String tenantId, String billNo, Long confirmationId,
                                          String operator, String approvalNo) {
        requireApprovalOrOpen("PROFIT_BALANCE_VOID", tenantId, billNo, operator, approvalNo);
        assertLegacyConfirmed(billNo, confirmationId, operator);
        ProfitBillPO bill = legacyBill(tenantId, billNo);
        bill.status = "FAILED";
        bill.failReason = "BALANCE_LEGACY_VOID";
        billMapper.update(bill, new Update<ProfitBillPO>().eq("id", bill.id).eq("tenant_id", tenantId));
        markApprovalExecuted(approvalNo);
        opLog(tenantId, operator, "BALANCE_VOID", billNo,
                "存量分润作废：BALANCE → FAILED，审批单 " + approvalNo);
        return bill;
    }

    /**
     * S09：存量分润改派/作废的审批单附加闸门（两段式）。
     *
     * <p>契约未装配（单测/旧部署）时行为与现有一致（不新增依赖，双人确认闸门不变）；
     * 装配后未携带审批单号 → 现场创建审批单（DRAFT，ref_no=账单号）并拒绝执行，
     * 拒绝文案带审批单号；携带审批单号 → 与 approval_order 交叉验证（存在 + APPROVED +
     * biz_type/ref_no 绑定本次账单）。</p>
     */
    private void requireApprovalOrOpen(String bizType, String tenantId, String billNo,
                                       String operator, String approvalNo) {
        com.pay.milipay.contracts.govern.ApprovalApi api = approvalApiProvider == null
                ? null : approvalApiProvider.getIfAvailable();
        if (api == null) {
            return;
        }
        if (approvalNo == null || approvalNo.isBlank()) {
            // 两段式幂等去重（39 号清单遗留 5）：已有未决审批单直接复用单号提示，不重复建 DRAFT
            String pending = api.findPendingByRef(bizType, billNo);
            if (pending != null && !pending.isBlank()) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "该账单已有未决审批单 " + pending + "（绑定账单 " + billNo + "），"
                                + "审批通过后携带审批单号重试，勿重复发起");
            }
            String created = api.createApproval(
                    new com.pay.milipay.contracts.govern.ApprovalApi.CreateCommand(
                            bizType, billNo, tenantId, null,
                            operator == null || operator.isBlank() ? "SYSTEM" : operator,
                            List.of("ADMIN"),
                            ("PROFIT_BALANCE_REASSIGN".equals(bizType) ? "存量分润改派" : "存量分润作废")
                                    + "（账单 " + billNo + "）",
                            "存量 BALANCE 账单处置须双人确认 + 审批：账单 " + billNo));
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "存量分润处置审批单已创建 " + created + "（绑定账单 " + billNo + "），"
                            + "审批通过后携带审批单号重试");
        }
        api.assertApproved(bizType, billNo, approvalNo);
    }

    /** S09：执行成功后审批单置 EXECUTED（防重放）；回写失败只留痕，不撤销已发生的账单变更。 */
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
            org.slf4j.LoggerFactory.getLogger(ProfitServiceImpl.class)
                    .error("审批单执行状态回写失败 approvalNo={}", approvalNo, e);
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
                "PROFIT", action, targetRef, null, summary,
                com.pay.milipay.common.trace.TraceContext.traceId()));
    }

    private void assertLegacyConfirmed(String billNo, Long confirmationId, String operator) {
        DualConfirmationApi api = dualConfirmationProvider == null
                ? null : dualConfirmationProvider.getIfAvailable();
        if (api == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "双人确认服务未装配");
        }
        api.assertConfirmed("PROFIT_BALANCE_HANDLE", billNo, confirmationId, operator);
    }

    private ProfitBillPO legacyBill(String tenantId, String billNo) {
        ProfitBillPO bill = billMapper.selectOne(new Query<ProfitBillPO>()
                .eq("tenant_id", tenantId).eq("bill_no", billNo).last("LIMIT 1"));
        if (bill == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!"BALANCE".equals(bill.payChannel)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "仅处理存量 BALANCE 账单");
        }
        return bill;
    }
}
